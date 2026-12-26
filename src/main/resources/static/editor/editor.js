// The blog editor. The API serves this page itself, so the sign-in cookie and
// the CSRF token work without any cross-site setup.

const WEBSITE = "https://hhaaon.github.io/personal-website/";
const UNSAVED_KEY = "unsaved-article";
const KEEP_AWAKE_MS = 10 * 60 * 1000;

const $ = (id) => document.getElementById(id);
const formatDate = new Intl.DateTimeFormat("en-GB", { dateStyle: "long" });

let articles = [];
let current = null; // The article as last saved, or null for a new one.
let lastTyped = 0;


// ---------- Talking to the API ----------

class ApiError extends Error {
    constructor(message, status, code) {
        super(message);
        this.status = status;
        this.code = code;
    }
}

async function request(method, path, body) {
    const headers = {};

    if (method !== "GET") {
        const csrf = await request("GET", "auth/csrf");
        headers[csrf.headerName] = csrf.token;
        headers["Content-Type"] = "application/json";
    }

    const slowTimer = setTimeout(() => {
        showStatus("The server is waking up. This can take a few minutes…");
    }, 4000);

    let response;
    let data = null;

    try {
        response = await fetch(path, {
            method,
            headers,
            body: body && JSON.stringify(body),
        });

        const text = await response.text();
        if (response.headers.get("Content-Type")?.includes("json")) {
            data = JSON.parse(text);
        }
    } catch {
        throw new ApiError("The server did not answer. Try again in a minute.");
    } finally {
        clearTimeout(slowTimer);
    }

    if (!response.ok) {
        throw new ApiError(messageFor(response, data), response.status, data?.code);
    }

    return data;
}

function messageFor(response, data) {
    if (data?.errors) {
        return Object.entries(data.errors)
            .map(([field, message]) => `${field}: ${message}`)
            .join(". ");
    }

    if (response.status === 429) {
        const minutes = Math.ceil(response.headers.get("Retry-After") / 60);
        return `Too many attempts. Try again in ${minutes} min.`;
    }

    return data?.message
        ?? `The server answered with an error (${response.status}). Try again in a minute.`;
}

// Runs an action, and first asks for a sign-in whenever the session has ended.
// The text in the editor stays where it is.
async function withSession(action) {
    for (;;) {
        try {
            return await action();
        } catch (error) {
            if (error.code === "ACCESS_DENIED") {
                await request("POST", "auth/logout");
                await signIn("This account may not publish. Use the author's account.");
            } else if (error.status === 401) {
                await signIn();
            } else {
                throw error;
            }
        }
    }
}

// One action at a time: buttons wait until the last one has finished.
async function run(label, action) {
    const buttons = document.querySelectorAll("main button, .bar button");

    buttons.forEach((button) => { button.disabled = true; });
    showStatus(label);

    try {
        await withSession(action);
    } catch (error) {
        showStatus(error.message, true);
    } finally {
        buttons.forEach((button) => { button.disabled = false; });
    }
}


// ---------- Signing in and out ----------

let finishSignIn;

function signIn(message = "") {
    $("sign-in-message").textContent = message;
    $("sign-in").showModal();

    return new Promise((resolve) => { finishSignIn = resolve; });
}

// Nothing works without a sign-in, so Escape does not close this.
$("sign-in").addEventListener("cancel", (event) => event.preventDefault());

$("sign-in-form").addEventListener("submit", async (event) => {
    event.preventDefault();

    await submitForm(event.target, $("sign-in-message"), async () => {
        await request("POST", "auth/login", {
            email: $("email").value,
            password: $("password").value,
        });

        $("password").value = "";
        $("sign-in").close();
        finishSignIn();
    });
});

$("sign-out").addEventListener("click", () => {
    if (!mayDiscard()) return;

    run("Signing out…", async () => {
        await request("POST", "auth/logout");
        localStorage.removeItem(UNSAVED_KEY);
        location.reload();
    });
});

$("change-password").addEventListener("click", () => {
    $("password-form").reset();
    $("password-message").textContent = "";
    $("password-dialog").showModal();
});

$("password-cancel").addEventListener("click", () => $("password-dialog").close());

$("password-form").addEventListener("submit", async (event) => {
    event.preventDefault();

    await submitForm(event.target, $("password-message"), async () => {
        await withSession(() => request("PUT", "auth/password", {
            currentPassword: $("current-password").value,
            newPassword: $("new-password").value,
        }));

        $("password-dialog").close();
        showStatus("Password changed. Other devices are signed out.");
    });
});

async function submitForm(form, message, action) {
    const button = form.querySelector(".solid");

    button.disabled = true;
    message.textContent = "";

    try {
        await action();
    } catch (error) {
        message.textContent = error.message;
    } finally {
        button.disabled = false;
    }
}


// ---------- The list of articles ----------

async function loadArticles() {
    const loaded = [];
    let page = 0;
    let totalPages;

    do {
        const result = await request("GET", `admin/posts?size=100&page=${page}`);
        loaded.push(...result.items);
        totalPages = result.totalPages;
        page += 1;
    } while (page < totalPages);

    articles = loaded;
}

function showArticles() {
    $("articles").replaceChildren(...articles.map((article) => {
        const button = document.createElement("button");
        const details = document.createElement("span");
        const item = document.createElement("li");

        button.type = "button";
        button.textContent = article.title;
        if (article.id === current?.id) button.setAttribute("aria-current", "true");
        button.addEventListener("click", () => {
            if (mayDiscard()) open(article);
        });

        details.textContent = stateOf(article);
        button.append(details);
        item.append(button);

        return item;
    }));
}

function stateOf(article) {
    return article.publishedAt
        ? `Published ${formatDate.format(new Date(article.publishedAt))}`
        : "Draft";
}


// ---------- Writing ----------

function open(article) {
    current = article;
    fill(article?.title ?? "", article?.content ?? "");
    localStorage.removeItem(UNSAVED_KEY);
    showStatus("");
    showArticles();
}

function fill(title, content) {
    $("title").value = title;
    $("content").value = content;
    showPreview(false);
    showState();
}

function hasUnsavedText() {
    // The text field turns every line ending into \n.
    const savedContent = (current?.content ?? "").replace(/\r\n?/g, "\n");

    return $("title").value !== (current?.title ?? "")
        || $("content").value !== savedContent;
}

function mayDiscard() {
    return !hasUnsavedText() || confirm("Discard the text you have not saved?");
}

function showState() {
    const published = Boolean(current?.publishedAt);

    $("publish").hidden = published;
    $("save-draft").hidden = published;
    $("save-changes").hidden = !published;
    $("unpublish").hidden = !published;
    $("delete").hidden = !current;

    const state = current ? stateOf(current) : "New article";
    $("state").textContent = hasUnsavedText() ? `${state}, not saved` : state;
}

function showStatus(message, isError = false) {
    $("status").textContent = message;
    $("status").classList.toggle("error", isError);
}

// Keeps the text in this browser until it is saved.
function onInput() {
    lastTyped = Date.now();
    showState();

    if (hasUnsavedText()) {
        localStorage.setItem(UNSAVED_KEY, JSON.stringify({
            id: current?.id,
            version: current?.version,
            title: $("title").value,
            content: $("content").value,
        }));
    } else {
        localStorage.removeItem(UNSAVED_KEY);
    }
}

function restoreUnsavedText() {
    const unsaved = JSON.parse(localStorage.getItem(UNSAVED_KEY));

    if (!unsaved) {
        open(null);
        return;
    }

    const article = articles.find(({ id }) => id === unsaved.id);

    // The old version makes the API notice if the article has changed since.
    current = article ? { ...article, version: unsaved.version } : null;
    fill(unsaved.title, unsaved.content);
    showArticles();
    showStatus("Your unsaved text is back.");
}

// Windows PowerShell saves text as UTF-16, almost everything else as UTF-8.
async function readText(file) {
    const bytes = new Uint8Array(await file.arrayBuffer());
    const isUtf16 = bytes[0] === 0xff && bytes[1] === 0xfe;

    return new TextDecoder(isUtf16 ? "utf-16le" : "utf-8").decode(bytes);
}

// The rule of scripts/publish.ps1: a first line "# My title" is the title.
function splitTitle(text) {
    const match = text.replace(/\r\n?/g, "\n").trim()
        .match(/^# +([^\n]+)\n+([\s\S]+)$/);

    return match && { title: match[1].trim(), content: match[2].trim() };
}

function save(published, doneMessage) {
    if (!$("title").value.trim()) {
        const parts = splitTitle($("content").value);
        if (parts) fill(parts.title, parts.content);
    }

    const title = $("title").value.replace(/\s+/g, " ").trim();
    const content = $("content").value;

    if (!title || !content.trim()) {
        showStatus("Write a title and some text first.", true);
        return;
    }

    $("title").value = title;

    run("Saving…", async () => {
        const saved = await send({ title, content, published });
        if (!saved) return;

        // The text may have changed while saving, and is then still unsaved.
        current = saved;
        onInput();
        articles = [saved, ...articles.filter(({ id }) => id !== saved.id)];
        showArticles();

        showStatus(doneMessage);
        if (saved.publishedAt) $("status").append(" ", linkTo(saved));
    });
}

async function send(article) {
    if (!current) return request("POST", "posts", article);

    const path = `posts/${current.id}`;

    try {
        return await request("PUT", path, { ...article, version: current.version });
    } catch (error) {
        if (error.status === 404) {
            current = null;
            showState();
            throw new ApiError("This article was deleted. Save again to create it anew.");
        }

        if (error.status !== 409) throw error;

        if (confirm("This article was changed on another device. Replace it with your text?")) {
            return request("PUT", path, article);
        }

        showStatus("Not saved. Your text is still here.", true);
        return null;
    }
}

function linkTo(article) {
    const link = document.createElement("a");
    link.href = `${WEBSITE}blog-post.html?id=${article.id}`;
    link.target = "_blank";
    link.textContent = "See it on the website";
    return link;
}

function showPreview(visible) {
    $("preview").hidden = !visible;
    $("content").hidden = visible;
    $("preview-toggle").setAttribute("aria-pressed", visible);
    $("preview-toggle").textContent = visible ? "Back to writing" : "Preview";

    if (!visible) return;

    const text = renderMarkdown($("content").value);

    // Following a link must not close the editor.
    for (const link of text.querySelectorAll("a")) link.target = "_blank";

    $("preview").replaceChildren(text);
}

for (const field of [$("title"), $("content")]) {
    field.addEventListener("input", () => {
        showStatus("");
        onInput();
    });
}

// A long title wraps, but it is still a single line of text.
$("title").addEventListener("keydown", (event) => {
    if (event.key !== "Enter") return;

    event.preventDefault();
    $("content").focus();
});

document.addEventListener("keydown", (event) => {
    if (event.key !== "s" || !(event.ctrlKey || event.metaKey)) return;

    event.preventDefault();
    if (!$("save-changes").disabled) {
        $(current?.publishedAt ? "save-changes" : "save-draft").click();
    }
});

$("publish").addEventListener("click", () => save(true, "Published."));
$("save-draft").addEventListener("click", () => save(false, "Draft saved."));
$("save-changes").addEventListener("click", () => save(true, "Changes saved."));
$("unpublish").addEventListener("click", () => save(false, "Unpublished. It is a draft again."));

$("delete").addEventListener("click", () => {
    if (!confirm(`Delete "${current.title}"? This cannot be undone.`)) return;

    run("Deleting…", async () => {
        const { id } = current;
        await request("DELETE", `posts/${id}`);

        articles = articles.filter((article) => article.id !== id);
        open(null);
        showStatus("Deleted.");
    });
});

$("new-article").addEventListener("click", () => {
    if (!mayDiscard()) return;

    open(null);
    $("title").focus();
});

$("preview-toggle").addEventListener("click", () => showPreview($("preview").hidden));

$("file").addEventListener("change", async () => {
    const [file] = $("file").files;
    if (!file) return;

    const text = await readText(file);
    $("file").value = "";

    if ($("content").value.trim() && !confirm("Replace the text in the editor?")) return;

    const parts = splitTitle(text);
    fill(parts?.title ?? $("title").value, parts?.content ?? text);
    onInput();
});

// The free server sleeps after 15 minutes without requests, and forgets every
// sign-in. Keep it awake while someone is writing.
setInterval(() => {
    if (Date.now() - lastTyped < KEEP_AWAKE_MS) fetch("auth/me").catch(() => {});
}, KEEP_AWAKE_MS);

run("Loading your articles…", async () => {
    await loadArticles();
    restoreUnsavedText();
});
