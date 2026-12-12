# Closet-Queen

[Browser demo](https://riaayadav.github.io/TRIP-PLANNER/Closet-Queen/) · [Source](https://github.com/riaayadav/Closet-Queen)

The Pages edition uses the same interface as the Java application. Explore both roles using the demo buttons. Data stays in IndexedDB on this browser. All local profiles share one sandbox. Use sample details only. Sign out and select Reset demo to restore the examples. The Java version below provides server sessions and a shared SQL database.

## Build and test the Pages edition

Run these commands from the repository root with Python 3 and Node.js installed.

~~~sh
python pages/build.py dist/Closet-Queen
python -m http.server 8193 --bind 127.0.0.1 --directory dist
~~~

Visit http://127.0.0.1:8193/Closet-Queen/ in a modern browser. In another terminal run the mobile smoke tests with Playwright and Chromium.

~~~sh
npm install --no-save --package-lock=false playwright
npx playwright install chromium
node pages/smoke.cjs
~~~

The gh-pages branch contains the browser build. The public demo is deployed as the Closet-Queen directory on the TRIP-PLANNER gh-pages branch. Update both copies when publishing a new build.

# Closet Muse — Personal Style Studio

A complete college project based on the Closet Queen smart wardrobe concept. Built with **Java 17+, HTML, CSS, JavaScript, JDBC, Jakarta Servlets and MVC**. Includes client and administrator interfaces, real SQL persistence, image uploads and original offline clothing illustrations.

## Run on Windows

1. Install a **JDK 17 or later** and ensure `java` and `javac` are on PATH. Java 25 is installed on the development computer.
2. Double-click **START-CLOSET-MUSE.bat** in this folder.
3. Open **http://localhost:8080**. Leave the command window running.
4. Stop with Ctrl+C in that window. Your data stays in `data/closet-muse.mv.db` and uploaded images in `data/uploads`.

No Maven, separate Tomcat installation, internet connection or MySQL server is needed for the default run. Required Java libraries are included in `lib/`. The launcher compiles the actual Java source every time; there is no mock backend. The app binds to the local computer by default.

### Demo accounts

| Role | Email | Password |
|---|---|---|
| Client | riya@closetmuse.local | Muse@12345 |
| Admin | admin@closetmuse.local | Admin@12345 |

The login page has demo buttons. New registrations create empty, private client closets. The seeded client has eight illustrated items and a saved outfit. These accounts are created only on an empty database. Change the demo passwords before making the application accessible to other computers. The admin password can also be set using `ADMIN_PASSWORD` before the first startup.

## Features

**Client:** registration and login; dashboard; create/edit/delete clothing; JPEG/PNG upload; category, season, color, search and availability filters; outfit builder and editing; occasion/season filters; favorites; laundry status; one outfit per calendar date; profile and password changes; feedback and admin replies; content reports; announcements and seasonal style notes.

**Admin:** dashboard and activity; searchable client list and profile details; activate/deactivate/delete client accounts; category/season/occasion CRUD; recommendation-rule CRUD; content moderation and report resolution; feedback status and replies; announcement CRUD; editable welcome banner; category and seasonal usage reports; daily registration totals; CSV report export; profile and password changes.

### Data integrity rules

- Each client can access only their own wardrobe, outfits, plans, feedback and uploads. Admins have explicitly protected management access.
- Outfits contain 2–12 distinct owned pieces. Items in laundry cannot be added to saved outfits or new calendar plans.
- Deleting an outfit also deletes its plans, while retaining the clothes.
- Clients cannot delete clothes still used in outfits. Edit/delete the referencing outfits first.
- Admin content removal detaches the piece from outfits and removes outfits left empty. Existing partially populated outfits should be restyled before saving again.
- One plan per client/date; saving the same date changes that day's plan. Past dates cannot be newly planned.
- Labels in use cannot be deleted. Foreign keys preserve references.
- Disabled accounts lose access on their next API request. Admin accounts cannot be deleted/deactivated through client management.

## Architecture / MVC

```text
Browser HTML/CSS/JavaScript views
          | HTTP + session cookie + CSRF token
          v
ApiServlet (Controller)
          | validates session and routes requests
          v
StudioService (business rules / transaction boundaries)
          | uses User domain identity
          v
Dao + Database (JDBC prepared statements / Model persistence)
          |
          v
H2 file database (default) or MySQL (configuration)
```

The View is HTML/CSS/JavaScript, not JSP. The user-requested Java/Servlet/JDBC/MVC stack is implemented directly, without Spring, Hibernate or a Node backend. Tomcat is embedded in `Main.java`; `ApiServlet` is a real `HttpServlet` registered at `/api/*`.

```text
src/main/java/com/closetmuse/
  Main.java                       Embedded Tomcat launcher
  controller/ApiServlet.java       HTTP/session/upload controller
  service/StudioService.java       Validation, ownership and business rules
  service/Passwords.java           Salted PBKDF2 password hashing
  model/User.java                  User domain record
  dao/Dao.java                     JDBC prepared-query helper
  dao/Database.java                Connections, schema and demo seed
src/main/resources/schema.sql     Relational schema
src/main/webapp/index.html         HTML entry view
src/main/webapp/assets/            CSS, JS, original SVG illustrations
tests/                            HTTP integration and view render checks
docs/                             College documentation / MySQL setup
lib/                              Runtime dependencies
```

## Use MySQL instead of H2

MySQL is optional. The same JDBC DAO and schema support MySQL 8+. This configuration does not migrate existing H2 data; it initializes a separate database.

1. Install/start MySQL 8+.
2. Review `docs/mysql-setup.sql`, replace the example password, and execute it in MySQL Workbench or the MySQL CLI.
3. From PowerShell in this project folder:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/closet_muse?serverTimezone=Asia/Kolkata'
$env:DB_USER = 'closet_muse'
$env:DB_PASSWORD = 'YOUR_APPLICATION_PASSWORD'
.\start.ps1
```

Environment settings apply to that terminal. Do not commit real passwords. For a local MySQL installation that rejects public key retrieval, configure its authentication/TLS appropriately; do not weaken remote database transport settings for convenience.

## Other launch options

```powershell
# Different port (when 8080 is occupied)
$env:PORT = '8081'
.\start.ps1

# Maven alternative, if Maven 3.9+ is installed
mvn compile exec:java
```

For a LAN demonstration, explicitly set `BIND_ADDRESS` to an appropriate interface address and configure the Windows firewall. For public deployment, use a Java-capable host with HTTPS, secure session cookie configuration, private database credentials, backups, operational limits and changed demo credentials. This deliverable runs locally; it is not publicly hosted.

## Verification

With the app running and the original demo passwords unchanged:

```powershell
python tests/integration.py http://127.0.0.1:8080
node --check src/main/webapp/assets/app.js
node tests/render-check.mjs
```

Integration tests create two temporary clients and exercise positive and negative HTTP flows, then delete their accounts. Run these against a development database: tests briefly change/restore the banner, add/remove labels/rules/announcements, and leave audit activity and a test image. View tests render all client/admin pages with live server data; they are not browser interaction or screenshot tests.

See `docs/TEST-RESULTS.md` for the actual verification results and limitations. No finite test suite guarantees zero bugs.

## College demonstration

See `docs/COLLEGE-PROJECT.md` for the project abstract, objectives, database relationships, MVC explanation, demo script and viva questions.

## Third-party components

Tomcat 10.1.59 (Apache 2.0), Jackson 2.18.6 (Apache 2.0), H2 2.3.232 (MPL 2.0 / EPL 1.0), MySQL Connector/J 9.4.0 (GPLv2 with Universal FOSS Exception). Licenses/notices are included in the respective JARs and documented in `docs/THIRD-PARTY.md`.
