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

From then on, every change on `main` goes live by itself.

Flyway creates the tables on the first start. Migration V5 deletes all posts,
so do not point this at a database that is still on V4 or earlier.

## 3. Your account

Only an admin can publish, and `render.yaml` keeps visitors from registering.
Create your account in Neon's **SQL Editor**, with your email in lower case and
a temporary password:

```sql
CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO users (email, password_hash, role)
VALUES (
    'you@example.com',
    '{bcrypt}' || crypt('temporary password', gen_salt('bf', 10)),
    'ADMIN'
)
ON CONFLICT (email) DO UPDATE
SET password_hash = EXCLUDED.password_hash, role = EXCLUDED.role;
```

Then sign in at `https://<your-api>.onrender.com` and choose **Change
password**. If you ever forget your password, run the same statement again.

## 4. Write and publish

Open `https://<your-api>.onrender.com` on a computer or phone. Write in
Markdown, then choose **Publish**, or **Save draft** to finish it later.
Published articles appear on the website at once.

Images need an address on the web, for example in the website's `images` folder:

```markdown
![What the image shows](https://example.github.io/images/photo.png)
```

### From a file

On Windows, an article can also be published from a Markdown file. Its first
line is the title:

```markdown
# My title

The first paragraph.
```

Drop the file on `Publish article.cmd`, or double-click that to choose one.
Publishing the same file again replaces its article, including any changes made
in the browser since.

For another server, or to choose which article to replace (its number is at the
end of its address on the website, such as `?id=3`):

```powershell
.\scripts\publish.ps1 -Api https://<your-api>.onrender.com -Email you@example.com -File .\articles\my-article.md -Id 3
```

## 5. Website

In `config.js` of the website, set:

```js
const API_URL = "https://<your-api>.onrender.com/posts";
```

## Good to know

- A free server forgets sign-ins when it sleeps or restarts. The editor then
  asks for your password and keeps your text.
- Ten wrong passwords from one address block it for up to 15 minutes.
- To try the image locally:
  `docker build -t blog-api .` and then `docker run --memory 512m -p 8080:8080`
  with the variables above.
