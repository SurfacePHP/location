<p align="center">
  <a href="https://github.com/SurfacePHP/surface"><img src="docs/banner.svg" alt="SurfacePHP Location" width="100%"></a>
</p>

<p align="center"><strong>Get one foreground location fix without background tracking.</strong></p>

<p align="center">
  <a href="https://packagist.org/packages/surfacephp/location"><img alt="Packagist downloads" src="https://img.shields.io/packagist/dt/surfacephp/location?style=flat-square&amp;logo=packagist"></a>
</p>

<p align="center">
  <a href="#installation">Installation</a> ·
  <a href="#usage">Usage</a> ·
  <a href="src/Location.php">PHP API</a> ·
  <a href="https://github.com/SurfacePHP/surface/blob/main/docs/plugins.md">Plugin guide</a> ·
  <a href="LICENSE">MIT</a> ·
  <a href="#sponsors">Sponsors</a>
</p>

## Installation

```sh
composer require surfacephp/location
```

Rebuild your app. [Platform support](https://github.com/SurfacePHP/surface/blob/main/docs/plugin-platforms.md)

On iOS the development backend requests one foreground Core Location fix.
Set `SURFACE_APPLE_NSLocationWhenInUseUsageDescription` to explain its purpose.

## Usage

Request coordinates when the user taps Locate:

```php
use Surface\Location\Location;

Location::current()->then(function ($position): void {
    if ($position !== false) {
        echo $position['latitude'], ', ', $position['longitude'];
    }
});
```

<details>
<summary>API notes and limitations</summary>

Call the operation from an explicit foreground user action. Android asks for
foreground location permission through the system dialog when necessary; approximate permission is
accepted. The result contains `latitude` and `longitude` in decimal degrees,
`accuracy` in meters (or `null` if unavailable), and `timestamp` in Unix
milliseconds. Android may supply a recent cached location.

A single acquisition times out after 30 seconds and is cancelled if the
app leaves the foreground. Permission denial or cancellation resolves to
`false`. Disabled location services and unavailable providers reject the request. There is
no background location permission, tracking service, or continuous updates.

</details>

## Sponsors

**Fully funded by [Layeron](https://layeron.dev).** · [Open Collective](https://opencollective.com/surfacephp) · [Become a sponsor](https://github.com/SurfacePHP/surface#sponsors)


## Desktop support

Linux current requests one user-approved fix from the XDG Location portal. Requires a portal backend supporting location and a working GeoClue provider. The request times out after 60 seconds.
