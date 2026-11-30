# Retro Játék Kölcsönző

**Laravel webalkalmazás · REST API · Java Swing asztali kliens · MySQL**  
**Verzió:** 2.4.0

A Retro Játék Kölcsönző egy oktatási célú szoftverrendszer, amely régebbi PC-játékok nyilvántartását, keresését, foglalását és kölcsönzésük adminisztrációját támogatja. A felhasználók böngészőből érik el a katalógust, az adminisztráció pedig a webes felületen és a Java asztali kliensen keresztül végezhető.

A projekt a **Külkergimi szoftverfejlesztő és -tesztelő képzésének vizsgaremekeként** készült. Nem nyilvános, éles kölcsönzési szolgáltatás.

## Fő funkciók

- Játékkatalógus, részletes adatlapok, keresés és szűrés.
- Regisztráció, bejelentkezés és felhasználói foglalások.
- Játékok, felhasználók, foglalások és kölcsönzések adminisztrációja.
- Kölcsönzés átvétele, visszahozatal, játékok inaktiválása.
- REST API-n keresztül kommunikáló Java asztali adminisztrációs kliens.

## Technológiák

| Terület | Technológia |
|---|---|
| Webalkalmazás és API | PHP 8.2+, Laravel 12, Laravel Sanctum |
| Adatbázis | MySQL / MariaDB |
| Webes felület | Blade, HTML, CSS, JavaScript |
| Asztali alkalmazás | Java Swing |
| Telepítő | Windows EXE |

## Könyvtárak és fájlok

| Elérési út | Tartalom |
|---|---|
| `app/` | Laravel kontrollerek, modellek, üzleti logika és konzolparancsok |
| `routes/web.php` | Weboldal útvonalai |
| `routes/api.php` | REST API végpontjai |
| `resources/views/` | Blade nézetek |
| `public/` | Nyilvános CSS-, JavaScript- és képfájlok |
| `database/migrations/` | Adatbázistáblák létrehozása és módosításai |
| `database/seeders/` | Kezdő játékadatok betöltése |
| `adatbazis/` | Adatbázismodell és kapcsolódó dokumentáció |
| `java-client/` | Java-forráskód és futtatható JAR |
| `windows telepito/` | Windows-telepítő EXE |
| `tests/`, `tesztek/` | Automatizált tesztek és tesztanyagok |
| `.env.example` | Helyi környezeti beállítások mintája |

## Telepítés és indítás

A következő parancsokat a projekt **gyökérkönyvtárában**, az `artisan` és a `composer.json` mellett kell futtatni. Windows alatt használható például a VS Code PowerShell-terminálja.

**Szükséges:** PHP 8.2 vagy újabb, Composer, MySQL/MariaDB (például XAMPP), Node.js és npm. A Java JAR külön indításához Java 17 vagy újabb szükséges.

### 1. Függőségek és konfiguráció

```powershell
composer install
npm install
Copy-Item .env.example .env
php artisan key:generate
```

A `.env` fájlban állítsd be a helyi adatbázis kapcsolatát. Példa XAMPP-hoz:

```dotenv
APP_NAME="Retro Játék Kölcsönző"
APP_URL=http://127.0.0.1:8001
DB_CONNECTION=mysql
DB_HOST=127.0.0.1
DB_PORT=3306
DB_DATABASE=retro_jatek_kolcsonzo
DB_USERNAME=root
DB_PASSWORD=
```

A `DB_USERNAME` és `DB_PASSWORD` értéke a saját MySQL-beállításodtól függ. A `retro_jatek_kolcsonzo` nevű üres adatbázist előbb hozd létre phpMyAdminban vagy MySQL-ben. A `.env` fájl nem része a GitHub-repozitóriumnak.

### 2. Adatbázis előkészítése

**Új, üres adatbázishoz:**

```powershell
php artisan migrate
php artisan db:seed --class=GameSeeder
php artisan retro:create-admin
```

A játékbetöltés a `database/seeders/retro_games_1000.csv` fájlból történik. Az adminlétrehozó parancs bekéri a nevet, az e-mail-címet és a jelszót. A korábban elkészített, kibővített játékadatokhoz külön adatfrissítő SQL vagy a megfelelő adatbázismentés szükséges; a seeder önmagában nem állítja vissza a teljes korábbi adatállományt.

Ha egy **meglévő, teljes SQL-adatbázismentést** állítasz vissza, azt külön importáld a phpMyAdminban; ilyenkor ne töltsd be újra ugyanazokat a táblákat migrációval.

### 3. Weboldal és REST API indítása

```powershell
npm run build
php artisan optimize:clear
php artisan serve --host=127.0.0.1 --port=8001
```

A Laravel szerver futása közben elérhető címek:

- **Weboldal:** http://127.0.0.1:8001
- **Felhasználói bejelentkezés:** http://127.0.0.1:8001/bejelentkezes
- **Adminbejelentkezés:** http://127.0.0.1:8001/admin/bejelentkezes
- **API-ellenőrzés:** http://127.0.0.1:8001/api/ping

Fejlesztés közben a `npm run dev` paranccsal is futtatható a Vite egy második terminálban.

### 4. Java asztali kliens

A Laravel API és a MySQL maradjon elindítva. Új terminálban:

```powershell
java -jar .\java-client\RetroArcade-v2.4.0.jar
```

Az asztali kliens alapértelmezett API-címe: `http://127.0.0.1:8001/api`. Az alkalmazásban adminisztrátori fiókkal lehet belépni.

Windows alatt a `windows telepito/Retro_Jatek_Kolcsonzo_Setup_2.4.0.exe` fájlból is telepíthető a kliens. **A telepítő nem telepíti a Laravel szervert és a MySQL-adatbázist.**

## Tesztelés

A Laravel automatizált tesztjei a projekt gyökérkönyvtárából indíthatók:

```powershell
php artisan test
```

Az API-kérések ellenőrzésére Postman vagy Insomnia is használható. Az adminisztrátori végpontok hitelesítést igényelnek.

## Megjegyzés

A projekt bemutatási és oktatási célra készült. A játékcímek és megnevezések a megfelelő jogosultakhoz tartoznak; a rendszer nem áll kapcsolatban a játékok kiadóival. Valódi kölcsönzési szolgáltatást nem nyújt.

---

**Vizsgaremek – Külkergimi, szoftverfejlesztő és -tesztelő képzés**  
**Készítette:** Farkas Tamás
