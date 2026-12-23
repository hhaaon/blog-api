# Deployment

A free setup: the API on [Render](https://render.com) and PostgreSQL on
[Neon](https://neon.com). Redis is left out, and reads go straight to
PostgreSQL.

A free Render service sleeps after 15 minutes without visitors. The next
visitor waits while it starts: about 100 seconds in a local test limited to
0.1 CPU and 512 MB, and possibly longer on Render. A paid plan does not sleep.

## 1. Database

1. Create a Neon project. Pick a region close to your visitors, and use the
   same area for Render.
2. Open **Connect**, turn connection pooling **off** (Flyway needs a direct
   connection) and note the host, database, user and password.

## 2. API

1. In Render, choose **New > Blueprint** and select this repository.
   `render.yaml` supplies the settings.
2. Fill in the values it asks for:

| Variable | Value |
|---|---|
| `DB_URL` | `jdbc:postgresql://<host>/<database>?sslmode=require` |
| `DB_USERNAME` | the Neon user |
| `DB_PASSWORD` | the Neon password |
| `FRONTEND_ORIGIN` | the website's address without a path or final slash, such as `https://example.github.io` |

3. When it is live, open `https://<your-api>.onrender.com/posts`. An empty
   blog answers with `"items":[]`.

Flyway creates the tables on the first start. Migration V5 deletes all posts,
so do not point this at a database that is still on V4 or earlier.

## 3. Your admin account

Only an admin can publish. In PowerShell:

```powershell
.\scripts\publish.ps1 -Api https://<your-api>.onrender.com -Email you@example.com -Register
```

Then make that account an admin in Neon's **SQL Editor**:

```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'you@example.com';
```

## 4. Publish

Save the article as a UTF-8 text file with an empty line between paragraphs:

```powershell
.\scripts\publish.ps1 -Api https://<your-api>.onrender.com -Email you@example.com -Title "My title" -File .\article.txt
```

## 5. Website

In `config.js` of the website, set:

```js
const API_URL = "https://<your-api>.onrender.com/posts";
```

## Good to know

- Anyone can register, but new accounts cannot publish. Registration has no
  rate limit yet.
- To try the image locally:
  `docker build -t blog-api .` and then `docker run --memory 512m -p 8080:8080`
  with the variables above.
