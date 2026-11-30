<?php

return [
    // A site key nyilvános; a secret kizárólag szerveroldalon használható.
    'site_key' => env('TURNSTILE_SITE_KEY', ''),
    'secret_key' => env('TURNSTILE_SECRET_KEY', ''),

    // Vesszővel elválasztott, pontos hostnevek (például www.sajatdomain.hu).
    'allowed_hostnames' => array_values(array_filter(array_map(
        'trim',
        explode(',', (string) env('TURNSTILE_ALLOWED_HOSTNAMES', 'localhost,127.0.0.1'))
    ))),
];
