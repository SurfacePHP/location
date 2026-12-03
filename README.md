# SurfacePHP Location

Optional MIT-licensed Android plugin for a one-shot foreground location.

```sh
composer require surfacephp/location
```

From a foreground app action:

```php
use Surface\Location\Location;

Location::current()->then(
    fn ($position) => print json_encode($position),
    fn ($error) => print $error->getMessage(),
);
```

Call the operation from an explicit foreground user action. Android asks for
foreground location permission through the system dialog when necessary; approximate permission is
accepted. The result contains `latitude` and `longitude` in decimal degrees,
`accuracy` in meters (or `null` if unavailable), and `timestamp` in Unix
milliseconds. Android may supply a recent cached location.

A single acquisition times out after 30 seconds and is cancelled if the
app leaves the foreground. Permission denial or cancellation resolves to
`false`. Disabled location services and unavailable providers reject the request. There is
no background location permission, tracking service, or continuous updates.
This plugin requires a packaged Android app with the plugin installed.
