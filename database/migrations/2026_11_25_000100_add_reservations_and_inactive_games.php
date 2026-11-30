<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        // A MySQL egy korabban sikertelen DDL-muvelet utan is megtarthat
        // bizonyos oszlopokat. Ezert a migracio ujrafuttathato.
        if (!Schema::hasColumn('games', 'is_active')) {
            Schema::table('games', function (Blueprint $table): void {
                $table->boolean('is_active')->default(true)->after('is_available');
            });
        }

        if (!Schema::hasColumn('games', 'inactive_reason')) {
            Schema::table('games', function (Blueprint $table): void {
                $table->string('inactive_reason', 255)->nullable()->after('is_active');
            });
        }

        if (!Schema::hasTable('reservations')) {
            Schema::create('reservations', function (Blueprint $table): void {
                $table->id();
                $table->foreignId('user_id')->constrained('users')->restrictOnDelete();
                $table->foreignId('game_id')->constrained('games')->restrictOnDelete();
                $table->string('status', 20)->default('pending');

                // DATETIME: nincs a MySQL TIMESTAMP implicit null-/zero-default problemaja.
                // A Laravel alkalmazas minden foglalasnal explicit erteket ad meg.
                $table->dateTime('reserved_at');
                $table->dateTime('expires_at');
                $table->dateTime('collected_at')->nullable();
                $table->dateTime('cancelled_at')->nullable();

                $table->timestamps();
                $table->index(['game_id', 'status', 'expires_at']);
                $table->index(['user_id', 'status']);
            });
        }

        if (!Schema::hasColumn('loans', 'reservation_id')) {
            Schema::table('loans', function (Blueprint $table): void {
                $table->foreignId('reservation_id')->nullable()->after('game_id')
                    ->constrained('reservations')->nullOnDelete();
            });
        }
    }

    public function down(): void
    {
        if (Schema::hasColumn('loans', 'reservation_id')) {
            Schema::table('loans', function (Blueprint $table): void {
                $table->dropConstrainedForeignId('reservation_id');
            });
        }

        Schema::dropIfExists('reservations');

        if (Schema::hasColumn('games', 'inactive_reason')) {
            Schema::table('games', function (Blueprint $table): void {
                $table->dropColumn('inactive_reason');
            });
        }

        if (Schema::hasColumn('games', 'is_active')) {
            Schema::table('games', function (Blueprint $table): void {
                $table->dropColumn('is_active');
            });
        }
    }
};
