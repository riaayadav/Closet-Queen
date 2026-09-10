# Closet Muse: Smart Wardrobe Management System

## Abstract

Closet Muse is a role-based web application that helps users organize clothing, compose outfits and plan what to wear. Clients maintain private digital wardrobes, upload photos, categorize pieces, track laundry and save favorite looks. Administrators maintain the platform's taxonomy, manage client access, moderate content, respond to feedback and inspect aggregate usage. Java Servlets handle HTTP requests, a service layer implements business rules, and JDBC prepared statements persist relational data. HTML, CSS and JavaScript provide a responsive interface. H2 enables a self-contained college demonstration, while MySQL can be selected through environment settings.

## Problem statement

Clothing is easy to accumulate but difficult to organize into usable combinations. Users may forget owned pieces, repeatedly choose the same outfits, or plan a look whose items are unavailable. A digital wardrobe provides searchable inventory, reusable combinations and a calendar, while a separate administrator role demonstrates a realistic multi-user application.

## Objectives

1. Maintain a private, searchable clothing inventory.
2. Create and edit outfits from owned, available clothing.
3. Track laundry and schedule outfits by date.
4. Support favorites, seasonal guidance and occasion filters.
5. Provide user and content administration with feedback resolution.
6. Demonstrate CRUD, MVC, Servlets, sessions, JDBC, relational constraints and transactions.

## Actors and modules

| Actor | Main capabilities |
|---|---|
| Guest | Register, sign in |
| Client | Closet, outfits, favorites, planner, laundry, profile, feedback, content reporting |
| Admin | Accounts, labels, rules, moderation, feedback, announcements, reports, profile |

## Database relationships

```mermaid
erDiagram
    USERS ||--o{ CLOTHING : owns
    USERS ||--o{ OUTFITS : creates
    USERS ||--o{ PLANS : schedules
    USERS ||--o{ FEEDBACK : submits
    USERS ||--o{ REPORTS : files
    USERS ||--o{ ACTIVITY : performs
    LABELS ||--o{ CLOTHING : categorizes
    LABELS ||--o{ OUTFITS : classifies
    LABELS ||--o{ RULES : defines
    OUTFITS ||--|{ OUTFIT_ITEMS : contains
    CLOTHING ||--o{ OUTFIT_ITEMS : belongs_to
    OUTFITS ||--o{ PLANS : scheduled_as
    CLOTHING ||--o{ REPORTS : concerns
```

`labels.kind` distinguishes category, season and occasion rows. Clothing references both a category and a season; outfits reference an occasion and a season. Services check the corresponding kind. `outfit_items` resolves the many-to-many relationship between clothes and outfits. `outfits.favorite` records the owner's favorite status. Clients and administrators share `users` with a role field. Announcements and settings are independent platform content. See `schema.sql` for exact columns, lengths, uniqueness and foreign keys.

## MVC explanation for the viva

- **Model:** `User`, `Dao`, `Database`, relational records and business state. DAO methods use prepared statements; the database enforces references and uniqueness.
- **View:** `index.html`, `style.css`, and rendering functions in `app.js`. These display data and collect input.
- **Controller:** `ApiServlet` receives HTTP requests, validates sessions and CSRF tokens, invokes business operations and returns JSON.
- **Service:** `StudioService` separates ownership checks and business logic from HTTP parsing. Outfit creation and editing run within a transaction, so the outfit row and its item relationships succeed together.

Example request: **Save an outfit** → JavaScript POST `/api/outfit/save` → Servlet verifies user/session/CSRF → Service validates name, taxonomy, ownership, number of pieces and laundry availability → DAO inserts outfit and item relationships with JDBC → Transaction commits → View refreshes from the database.

## Security and validation implemented

Salted PBKDF2-HMAC-SHA256 password hashes (210,000 iterations), session rotation on authentication, HttpOnly session cookie, 30-minute session timeout, per-request account activation checks, server-side admin authorization, per-user record ownership checks, CSRF header validation, prepared SQL statements, escaped HTML output, image format/dimension/size validation and re-encoding, private upload retrieval and bounded login/registration attempts per IP.

## Suggested 10-minute demonstration

1. Start the application and open the login page.
2. Use the client demo and explain the dashboard counts.
3. Add a clothing item with a photo; edit its color and notes.
4. Search and filter the wardrobe; toggle laundry and show availability.
5. Select available pieces, save an outfit and mark it favorite.
6. Plan the outfit on a future date. Demonstrate rejection of a past date or laundry item.
7. Send feedback and log out.
8. Use the admin demo. Show clients, categories and seasonal/occasion labels.
9. Reply to the feedback, add an announcement and inspect reports.
10. Sign in as the client again and show the response and announcement.

## Viva questions

**Why MVC?** Separating presentation, request handling and persistence makes the application easier to understand and change.

**Why PreparedStatement?** Values are passed separately from SQL syntax, preventing user input from changing the structure of a query.

**Why a transaction for an outfit?** Saving a parent outfit without all item relationships would create inconsistent data. Commit succeeds only after all required operations succeed; failure rolls back.

**How do you prevent accessing another user's clothes?** Service queries require both record ID and the authenticated user ID. The user ID comes from the server-side session, not form input.

**How is an admin distinguished?** A database role is loaded for the session identity on every request, and admin actions check it on the server.

**What is a session?** Server-side state associated with an opaque browser session cookie. It stores the authenticated user ID and CSRF token.

**Why a junction table?** An outfit can contain many clothes and a clothing item can belong to many outfits. The junction table models this many-to-many relationship.

**Why H2 and MySQL?** H2 provides a simple persistent, zero-server demo. MySQL supports a separately managed database deployment. Both are accessed through JDBC; MySQL must still be configured and verified in the target environment.

**Is this AI styling?** No. Recommendations are transparent administrator-authored season/occasion/category rules.

## Limitations and future scope

This is a college-scale application. Email verification/recovery, multi-admin role provisioning, external weather forecasts, AI recommendations, public outfit sharing, image editing and production deployment are not implemented. Season/category associations are expressed through clothing and recommendation rules rather than a separate seasonal-curation subsystem. The interface uses original vector clothing illustrations and gentle transitions; elaborate cursor trails and animated wardrobe doors from the concept's optional ideas are not included. Uploads are filesystem-based; deleted images are retained until a maintenance cleanup. Large-scale use would benefit from pagination, connection pooling, durable rate limits, migrations and object storage.
