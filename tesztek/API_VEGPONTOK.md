# Retro Játék Kölcsönző REST API (Laravel 12 + Sanctum)

Alap: `http://127.0.0.1:8001/api`. Kérésekhez `Accept: application/json`.

| Módszer | URL | Hitelesítés | Feladat |
|---|---|---|---|
| GET | `/games?search=doom&page=1&per_page=20` | Nem | Játéklista és keresés |
| GET | `/games/1` | Nem | Játék részletei, elérhetőség |
| POST | `/login` | Nem | Meglévő játékos belépése, token létrehozás |
| GET | `/me` | Bearer token | Saját alapadatok |
| GET | `/my-loans` | Bearer token | Saját kölcsönzési előzmények |
| POST | `/games/1/borrow` | Bearer token | Szabad játék kikölcsönzése |
| POST | `/logout` | Bearer token | Aktuális token visszavonása |

A POST `/login` JSON törzse: `{"email":"teszt@example.com","password":"<saját-jelszó>"}`.
A Java kliens a tokent csak a futása idején tartja a memóriában; nem menti fájlba.

**Biztonsági tesztek:**
1. `/games` vendégként `200`, `/my-loans` token nélkül `401`.
2. Helytelen jelszóval `/login` -> `401`.
3. Helyes jelszóval token érkezik, `/me` csak az adott felhasználó adatait adja.
4. Kikölcsönzött játéknál újabb `POST /games/{id}/borrow` -> `422`, duplikált kölcsönzés nem jön létre.
5. Adminban lezárt kölcsönzés után a játék újra elérhető.
6. Letiltott/törölt játékos tokenjével `403`.
7. `/logout` után a régi tokennel `/my-loans` -> `401`.
8. Admin a RETRO CONTROL-ban elrejti az oldalt: API `503`.
9. 101 oldalas lapozásnál max `per_page=50`; az API nem ad ki más játékos személyes adatait.

A Laravel visszajelzései: 200/201 siker, 401 nincs belépve,
403 fiók letiltva vagy nincs jogosultság, 404 nincs ilyen játék,
422 hibás adat vagy már kölcsönzött játék, 429 túl sok próbálkozás, 503 offline.
