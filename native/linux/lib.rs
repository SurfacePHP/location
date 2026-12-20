mod abi;

use serde_json::{json, Value};
use std::{
    sync::{
        mpsc::{self, Receiver, TryRecvError},
        Mutex,
    },
    time::Instant,
};
type Reply = Result<Value, String>;
struct Job {
    id: String,
    start: Instant,
    rx: Receiver<Reply>,
}
static JOB: Mutex<Option<Job>> = Mutex::new(None);
fn dispatch(op: &str, p: &Value) -> Reply {
    let mut slot = JOB.lock().map_err(|_| "worker unavailable")?;
    if op == "poll" {
        let job = slot
            .as_ref()
            .filter(|j| p["request"] == j.id)
            .ok_or("unknown request")?;
        let result = match job.rx.try_recv() {
            Ok(v) => v.map(|v| json!({"done":true,"value":v})),
            Err(TryRecvError::Empty) if job.start.elapsed().as_secs() < 600 => {
                return Ok(json!({"done":false}))
            }
            _ => Err("worker interrupted or timed out".into()),
        };
        *slot = None;
        return result;
    }
    if slot
        .as_ref()
        .is_some_and(|j| j.start.elapsed().as_secs() < 600)
    {
        return Err("busy".into());
    }
    static NEXT: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(1);
    let id = NEXT
        .fetch_add(1, std::sync::atomic::Ordering::Relaxed)
        .to_string();
    let (tx, rx) = mpsc::channel();
    let op = op.to_owned();
    let p = p.clone();
    std::thread::Builder::new()
        .spawn(move || {
            let _ = tx.send(perform(&op, &p).map_err(|e| e.to_string()));
        })
        .map_err(|_| "cannot spawn worker")?;
    *slot = Some(Job {
        id: id.clone(),
        rx,
        start: Instant::now(),
    });
    Ok(json!({"request":id}))
}
type Outcome<T = Value> = Result<T, Box<dyn std::error::Error>>;

use ashpd::desktop::location::{Accuracy, LocationProxy};
use futures_util::StreamExt;
fn perform(op: &str, _: &Value) -> Outcome {
    if op != "current" {
        return Err("unknown operation".into());
    }
    tokio::runtime::Builder::new_current_thread().enable_all().build()?.block_on(async{
        let proxy=LocationProxy::new().await?;
        let session=proxy.create_session(None,None,Some(Accuracy::Exact)).await?;
        let result=tokio::time::timeout(std::time::Duration::from_secs(60),async{
            let mut events=proxy.receive_location_updated().await?;
            proxy.start(&session,None).await?.response()?;
            while let Some(loc)=events.next().await{
                if loc.session_handle().as_str()==serde_json::to_value(&session)?.as_str().ok_or("invalid session")?{
                    return Ok(json!({"latitude":loc.latitude(),"longitude":loc.longitude(),"accuracy":loc.accuracy(),"timestamp":loc.timestamp().as_millis() as u64}))
                }
            }
            Err("no location".into())
        }).await;
        let _=session.close().await;
        result?
    })
}
