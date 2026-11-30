JAVA SWING – RETRO JÁTÉK KÖLCSÖNZŐ
================================
Java JDK 17+ szükséges. Dupla kattintás az INDITAS.bat fájlra.
Vagy: javac -encoding UTF-8 -d out RetroClient.java
      java -cp out RetroClient

A Laravel háttér futjon a 127.0.0.1:8001 címen.
Más API-cím használatakor: java -cp out RetroClient https://domain.example/api

Elérhető funkciók:
- játéklista, oldalak, keresés, részletes adatlap;
- felhasználói bejelentkezés meglévő webes fiókkal;
- saját kölcsönzések és játék kikölcsönzése;
- kijelentkezés, API-token visszavonás.

A program nem menti a tokent és a jelszót fájlba. A Java kliens nem
kapcsolódik közvetlenül a MySQL-hez: kizárólag HTTPS/HTTP JSON API-t használ.
Éles hálózaton kizárólag HTTPS-sel ajánlott használni!
