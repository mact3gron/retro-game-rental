<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\DB;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        Schema::table('users', function (Blueprint $table): void {
            $table->boolean('is_admin')->default(false);
            $table->timestamp('last_login_at')->nullable();
            $table->ipAddress('last_login_ip')->nullable();
        });

        Schema::create('site_settings', function (Blueprint $table): void {
            $table->id();
            $table->string('key')->unique();
            $table->string('value', 500);
            $table->timestamps();
        });

        // A tárhelyre feltöltés után az oldal alapból nem publikus.
        DB::table('site_settings')->insert([
            'key' => 'public_enabled',
            'value' => '0',
            'created_at' => now(),
            'updated_at' => now(),
        ]);
    }

    public function down(): void
    {
        Schema::dropIfExists('site_settings');
        Schema::table('users', function (Blueprint $table): void {
            $table->dropColumn(['is_admin', 'last_login_at', 'last_login_ip']);
        });
    }
};
