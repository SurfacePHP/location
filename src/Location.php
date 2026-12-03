<?php

declare(strict_types=1);

namespace Surface\Location;

use Surface\Native;
use Surface\NativeRequest;

final class Location
{
    public static function current(): NativeRequest
    {
        return Native::request('location', 'current');
    }
}
