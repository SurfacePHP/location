mod abi;

use serde_json::Value;

fn dispatch(operation: &str, _: &Value) -> Result<Value, String> {
    match operation {
        "current" => Err("Linux location requires a GeoClue-authorized desktop application and asynchronous provider integration; unavailable in this backend.".into()),
        _ => Err("Unknown location operation.".into()),
    }
}
