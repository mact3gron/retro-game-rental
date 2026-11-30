<?php

use Illuminate\Database\Migrations\Migration;
use Illuminate\Database\Schema\Blueprint;
use Illuminate\Support\Facades\Schema;

return new class extends Migration
{
    public function up(): void
    {
        if (! Schema::hasTable('messages')) {
            throw new \RuntimeException('Hiányzik a messages tábla. Előbb a korábbi migrációkat futtasd.');
        }
        // MySQL/MariaDB-kompatibilis DATETIME; a javító részleges futás után is újraindítható.
        if (! Schema::hasColumn('messages', 'admin_read_at')) {
            Schema::table('messages', function (Blueprint $table): void {
                $table->dateTime('admin_read_at')->nullable();
            });
        }
        if (! Schema::hasColumn('messages', 'admin_archived_at')) {
            Schema::table('messages', function (Blueprint $table): void {
                $table->dateTime('admin_archived_at')->nullable();
            });
        }
    }

    public function down(): void
    {
        if (Schema::hasTable('messages')) {
            if (Schema::hasColumn('messages', 'admin_archived_at')) {
                Schema::table('messages', function (Blueprint $table): void {
                    $table->dropColumn('admin_archived_at');
                });
            }
            if (Schema::hasColumn('messages', 'admin_read_at')) {
                Schema::table('messages', function (Blueprint $table): void {
                    $table->dropColumn('admin_read_at');
                });
            }
        }
    }
};
