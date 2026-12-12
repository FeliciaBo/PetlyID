# Petly ID

QR tags for pets. Scanning a tag shows the pet's info and how to reach the owner.

## Who can do what

| | Visitor (no account) | Owner | Admin |
|---|:-:|:-:|:-:|
| Scan a tag and see the pet's info | ✓ | ✓ | ✓ |
| Create an account | ✓ | | |
| Activate a new tag (links it to your account) | | ✓ | ✓ |
| Edit **own** pets (and upload their photo) | | ✓ | ✓ |
| Delete **own** account (erases their data) | | ✓ | |
| Edit **every** pet | | | ✓ |
| Create, print, unlink and retire tags | | | ✓ |
| Change user roles, remove (disable) users | | | ✓ |
| Read the privacy page | ✓ | ✓ | ✓ |

The rules are enforced on the server (`SecurityConfig` + `PetService`) and checked by
`AccessRulesTest`, which runs on every push.

**How a tag gets used:** an admin creates tags → prints the QR codes → the owner scans
their new tag → "Activate this tag" → logs in or creates an account → fills in the pet's details.
Tag codes are random (e.g. `K7MZ3QPA`), so nobody can guess other tags.

**Pet photos:** owners can upload one photo per tag on the edit page; it replaces the species
cartoon on the tag page. Photos are kept in the database (table `pet_photo`), because Render
clears the disk on every deploy. `PhotoProcessor` turns each upload upright, shrinks it to
about 80 KB and saves a new JPEG, so camera data such as GPS location is never stored.
Unlinking or retiring a tag deletes its photo. Unlinking a tag, removing a user and deleting
an account also clear the pet and contact details, so the next owner never sees the old ones. In the static archive the photo is saved as
`t/CODE/photo.jpg`, next to its page.

**Lost pets:** on the edit page an owner (or an admin) can press *Anmäl som försvunnet*. The
public tag page then starts with a red "Anmäld som försvunnen" box with the date, and My pets
shows a "Försvunnen" chip on the tile. *Hittat! Ta bort anmälan* takes it away again. The date
is stored in `pet.lost_since` (null = not lost). Unlinking, retiring and deleting an account
clear it, so a new owner never inherits an old report.

**Privacy and deleting an account:** `/privacy` explains what is stored, why and for how long
(GDPR). An owner can delete their own account on the Profile page, after a confirm page that
asks for their password. Unlike admin *Remove user* (which only disables the account), this
erases their data: the account and its login attempts are deleted, and on each of their tags the
photo and all pet and contact details are cleared. The tags stay in use and can be activated
again. Admins can't delete themselves, so there is always an admin left. Set `PRIVACY_NAME` and
`PRIVACY_EMAIL` on Render to show who runs the service and where to send privacy questions.
Every page (and the static archive) has a footer with the contact address `petly.id.uf@outlook.com`;
set `CONTACT_EMAIL` to change it.

## Project layout

```
src/main/java/se/petly/petlyid/
  user/       AppUser, Role, UserAdminService
  pet/        Pet, PetForm, PetService (permission rules), QrCodeService
  security/   SecurityConfig (who can open which page), login, first admin
  web/        Controllers for public, owner and admin pages
src/main/resources/
  templates/  The HTML pages (Thymeleaf) ← design these freely
  static/css/ style.css
  db/migration/  Database tables (Flyway)
src/test/     Tests for the access rules
Dockerfile, .github/workflows/ci.yml   Build + CI/CD
```

## Run it locally (IntelliJ)

1. **Java 25:** File → Project Structure → SDK → pick or download a JDK 25 (e.g. Temurin).
2. **Database:** with Docker Desktop running, in the project folder run `docker compose up -d`.
3. **First admin:** Run → Edit Configurations → PetlyIdApplication → Environment variables:
   `ADMIN_EMAIL=you@example.se;ADMIN_PASSWORD=choose-a-long-password`
4. Run `PetlyIdApplication`, then open http://localhost:5080
5. Log in as admin → **Admin** → create a few tags → open one of them (`/t/CODE`)
   in a private window to see what a visitor sees.

Run the tests: `mvn verify` (or the Maven panel → Lifecycle → verify), with Docker Desktop
running. The tests start their own throwaway PostgreSQL 17 in Docker (Testcontainers), so they
check the real database and the real migrations, and they never touch your `docker compose` data.

## Designing the pages

Templates are plain HTML in `src/main/resources/templates/` with a few `th:` attributes
that insert data. Change layout, text, classes and CSS freely. Keep:
- `th:action`, `th:field` and `th:object` on forms (they connect to the Java code and add
  the security token)
- `name="username"` and `name="password"` on the login form

| Page | File | Who sees it |
|---|---|---|
| Scanned tag | `tag.html` | everyone |
| Tag not activated yet | `tag-unclaimed.html` | everyone |
| Login / create account | `login.html`, `register.html` | everyone |
| Privacy | `privacy.html` | everyone |
| Profile, delete account | `profile.html`, `delete-account.html` | owner, admin |
| My pets | `my-pets.html` | owner, admin |
| Edit pet | `edit-pet.html` | owner (own pets), admin |
| Admin | `admin.html`, `print.html` | admin |
| Menu, `<head>` | `fragments.html` | all pages |

## Adding a field (example: microchip number)

1. New file `src/main/resources/db/migration/V2__add_microchip.sql`:
   `alter table pet add column microchip varchar(50);`
2. `Pet.java`: add `private String microchip;` + getter/setter
3. `PetForm.java`: add the field, getter/setter, and a line in `from()` and `applyTo()`
4. `edit-pet.html`: `<label>Microchip <input th:field="*{microchip}"></label>`
5. `tag.html`: `<p th:text="${pet.microchip}"></p>`

Never edit `V1__create_tables.sql` after it has run. Always add a new `V2__`, `V3__` … file.

## Deploy on Render

1. **Postgres:** New → Postgres → region **Frankfurt**. From its *Connections* section,
   note the internal **hostname, port, database, username, password**.
2. **Web service:** New → Web Service → your GitHub repo → language **Docker** →
   region **Frankfurt**. Environment variables:

   | Key | Value |
   |---|---|
   | `DB_URL` | `jdbc:postgresql://HOSTNAME:5432/DATABASE` |
   | `DB_USER` | username |
   | `DB_PASSWORD` | password |
   | `BASE_URL` | `https://tags.yourdomain.se` (what's printed in the QR codes) |
   | `ADMIN_EMAIL` | your email |
   | `ADMIN_PASSWORD` | a long password |
   | `PRIVACY_NAME` | who runs Petly ID, shown on the privacy page (optional) |
   | `PRIVACY_EMAIL` | address for privacy questions, shown on the privacy page (optional, defaults to `CONTACT_EMAIL`) |
   | `CONTACT_EMAIL` | contact address in the footer of every page (optional, defaults to `petly.id.uf@outlook.com`) |

3. **Settings → Auto-Deploy:** *After CI Checks Pass*. Now every push to `main` runs the
   tests in GitHub Actions, and Render only deploys if they pass.
4. **Settings → Custom Domains:** add `tags.yourdomain.se`, then add the CNAME it shows
   at your domain provider. Set this up **before printing QR codes**.

Render's free database expires after 30 days, so use it only for testing.

## Not built yet (good next steps)

- "Forgot password" / change password (needs an email provider, SMTP)
- A "lost" mode that highlights the pet as missing
