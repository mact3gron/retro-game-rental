<?php

namespace App\Console\Commands;

use App\Models\User;
use Illuminate\Console\Command;
use Illuminate\Support\Facades\Hash;

class CreateRetroAdmin extends Command
{
    protected $signature = 'retro:create-admin';
    protected $description = 'Helyi adminisztrátori fiók létrehozása a Retro Játék Kölcsönzőhöz';

    public function handle(): int
    {
        $name = trim((string) $this->ask('Admin neve', 'Admin'));
        $email = trim((string) $this->ask('Admin e-mail-címe'));
        $password = (string) $this->secret('Új jelszó (legalább 12 karakter)');

        if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
            $this->error('Érvénytelen e-mail-cím.');
            return self::FAILURE;
        }
        if (strlen($password) < 12) {
            $this->error('A jelszó legalább 12 karakter legyen.');
            return self::FAILURE;
        }

        $admin = User::firstOrNew(['email' => $email]);
        $admin->forceFill([
            'name' => $name !== '' ? $name : 'Admin',
            'password' => Hash::make($password),
            'is_admin' => true,
        ])->save();

        $this->info('Adminfiók elkészült. Belépés: /admin/bejelentkezes');
        return self::SUCCESS;
    }
}
