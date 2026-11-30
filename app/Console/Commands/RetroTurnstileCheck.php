<?php

namespace App\Console\Commands;

use Illuminate\Console\Command;
use Illuminate\Support\Facades\Http;

class RetroTurnstileCheck extends Command
{
    protected $signature = 'retro:turnstile-check';
    protected $description = 'Cloudflare Turnstile helyi beállításainak biztonságos ellenőrzése';

    public function handle(): int
    {
        $environment = app()->environment();
        $siteKey = trim((string) config('retro_turnstile.site_key', ''));
        $secret = trim((string) config('retro_turnstile.secret_key', ''));
        $allowedHosts = config('retro_turnstile.allowed_hostnames', []);
        $this->line('Laravel APP_ENV: '.$environment);
        $this->line('Site key beállítva: '.($siteKey !== '' ? 'igen' : 'NEM'));
        $this->line('Secret key beállítva: '.($secret !== '' ? 'igen' : 'NEM'));
        $this->line('Engedélyezett hostnevek: '.implode(', ', is_array($allowedHosts) ? $allowedHosts : []));
        $testSites = ['1x00000000000000000000AA', '2x00000000000000000000AB', '1x00000000000000000000BB', '2x00000000000000000000BB', '3x00000000000000000000FF'];
        $testSecrets = ['1x0000000000000000000000000000000AA', '2x0000000000000000000000000000000AA', '3x0000000000000000000000000000000AA'];
        $siteTest = in_array($siteKey, $testSites, true);
        $secretTest = in_array($secret, $testSecrets, true);
        if ($siteKey === '' || $secret === '') {
            $this->error('Hiányoznak a kulcsok a .env beállításból.');
            return self::FAILURE;
        }
        if ($siteTest !== $secretTest) {
            $this->error('Nem lehet teszt site keyt éles secret keyjel párosítani, vagy fordítva.');
            return self::FAILURE;
        }
        if (($siteTest || $secretTest) && ! app()->environment('local', 'testing')) {
            $this->error('Tesztkulcs éles APP_ENV mellett: az ellenőrzés biztonsági okból elutasítja.');
            return self::FAILURE;
        }
        if (! $siteTest) {
            $this->info('Éles kulcsok: a hálózati ellenőrzést egy valódi, friss böngészős tokennel lehet elvégezni.');
            return self::SUCCESS;
        }
        if ($secret !== '1x0000000000000000000000000000000AA' || $siteKey !== '1x00000000000000000000AA') {
            $this->warn('Nem a sikeres teszthez tartozó Always pass kulcspárt használod.');
        }
        try {
            $r = Http::asForm()->connectTimeout(5)->timeout(12)
                ->post('https://challenges.cloudflare.com/turnstile/v0/siteverify', [
                    'secret' => $secret, 'response' => 'XXXX.DUMMY.TOKEN.XXXX',
                ]);
            $result = $r->json();
            $this->line('Cloudflare HTTP állapot: '.$r->status());
            if ($r->successful() && is_array($result) && ($result['success'] ?? false) === true) {
                $this->info('A Cloudflare szerveroldali kapcsolat és a tesztkulcspár működik.');
                $this->line('Teszt-válasz hostname: '.($result['hostname'] ?? '(nincs)'));
                return self::SUCCESS;
            }
            $this->error('A Siteverify nem fogadta el a tesztet. Hibakódok: '.implode(', ', (array) ($result['error-codes'] ?? [])));
            return self::FAILURE;
        } catch (\Throwable $e) {
            $this->error('Nem sikerült a HTTPS-kapcsolat. '.get_class($e).': '.$e->getMessage());
            $this->warn('Ha SSL certificate problem / cURL error 60, a PHP CA tanúsítványútvonalát kell javítani, nem a TLS-ellenőrzést kikapcsolni.');
            return self::FAILURE;
        }
    }
}
