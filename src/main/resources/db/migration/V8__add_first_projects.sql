-- The projects that were written directly in the website's homepage before.
INSERT INTO projects (
    position, name, status, summary, technologies,
    code_url, image_url, image_description, article_url,
    article, published_at, version
)
SELECT
    position, name, status, summary, technologies,
    code_url, image_url, image_description, article_url,
    '', now(), 0
FROM (VALUES
    (
        0,
        'Knowledge',
        'Full-stack app, in development',
        E'The same idea turns up in ten books, and most note apps store it ten times.\n\nKnowledge stores each idea once, with everyone''s way of saying it underneath. Local AI models suggest connections, read whole books and answer questions from your own library.',
        'Spring Boot 4, PostgreSQL 18, React 19, TypeScript, Ollama',
        'https://github.com/hhaaon/My-knowledge-app',
        'https://hhaaon.github.io/personal-website/images/knowledge-map.webp',
        'The map in Knowledge: principles grouped by category, with one selected and dotted lines to two suggested connections',
        'https://hhaaon.github.io/personal-website/projects/knowledge.html'
    ),
    (
        1,
        'Blog API',
        '',
        'The backend behind this site''s Writing page and project list. If its Redis cache fails, reads fall back to PostgreSQL. Only the author or an admin can edit a post, and simultaneous edits cannot silently overwrite each other.',
        'Java 21, Spring Boot 4, PostgreSQL, Redis, Flyway',
        'https://github.com/hhaaon/blog-api',
        '',
        '',
        ''
    ),
    (
        2,
        'URL Shortener',
        '',
        'Redirects survive a Redis outage, but creating links stops, because a broken rate limiter should not let everyone in. The limiter is a token bucket that runs as one atomic Lua script.',
        'Java 21, JDBC, PostgreSQL, Redis',
        'https://github.com/hhaaon/URL-Shortener',
        '',
        '',
        ''
    ),
    (
        3,
        'Authentication Service',
        '',
        'Login built without Spring Security, so every step can be read: Argon2id password hashing, server-side sessions with idle and absolute expiry, and CSRF protection.',
        'Java 21, JDBC, PostgreSQL',
        'https://github.com/hhaaon/Authentication-Service',
        '',
        '',
        ''
    ),
    (
        4,
        'Knowledge OS',
        '',
        'An earlier experiment that searches Markdown notes by meaning. It taught me that a relevant passage is not always a useful one.',
        'Python, Streamlit, Ollama',
        '',
        '',
        '',
        'https://hhaaon.github.io/personal-website/projects/knowledge-os.html'
    )
) AS first_projects (
    position, name, status, summary, technologies,
    code_url, image_url, image_description, article_url
);
