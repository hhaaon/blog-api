// The blog editor. The API serves this page itself, so the sign-in cookie and
// the CSRF token work without any cross-site setup.

const WEBSITE = "https://hhaaon.github.io/personal-website/";
const UNSAVED_KEY = "unsaved-article";
const KEEP_AWAKE_MS = 10 * 60 * 1000;

const $ = (id) => document.getElementById(id);
const formatDate = new Intl.DateTimeFormat("en-GB", { dateStyle: "long" });

// What can be written here. "fields" maps the id of each field on the page to
// its name in the API.
const KINDS = {
    articles: {
        tab: "show-articles",
        noun: "article",
        path: "posts",
        items: [],
        fields: { title: "title", content: "content" },
        required: ["title", "content"],
        requiredMessage: "Write a title and some text first.",
        titlePlaceholder: "Title",
        contentPlaceholder: "Write in Markdown…",
        pageOf: ({ id }) => `blog-post.html?id=${id}`,
    },
    projects: {
        tab: "show-projects",
        noun: "project",
        path: "projects",
        items: [],
        fields: {
            title: "name",
            "project-summary": "summary",
            "project-technologies": "technologies",
            "project-code": "codeUrl",
            "project-image": "imageUrl",
            "project-image-description": "imageDescription",
            "project-status": "status",
            "project-article-url": "articleUrl",
            content: "article",
        },
        required: ["title", "project-summary"],
        requiredMessage: "Write a name and a summary first.",
        titlePlaceholder: "Project name",
        contentPlaceholder: "Optional. Write in Markdown: why you built it, how it works, what you learned…",
        pageOf: ({ id, article }) => (article.trim() ? `project.html?id=${id}` : "index.html#work"),
    },
};

const LINKS = ["project-code", "project-image", "project-article-url"];
const OPTIONS = ["project-image", "project-image-description", "project-status", "project-article-url"];

let kind = KINDS.articles;
let current = null; // The article or project as last saved, or null for a new one.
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


// ---------- The lists of articles and projects ----------

async function loadItems() {
    const articles = [];
    let page = 0;
    let totalPages;

    do {
        const result = await request("GET", `admin/posts?size=100&page=${page}`);
        articles.push(...result.items);
        totalPages = result.totalPages;
        page += 1;
    } while (page < totalPages);

    KINDS.articles.items = articles;
    KINDS.projects.items = (await request("GET", "admin/projects")).items;
}

function showItems() {
    const { items, noun } = kind;

    for (const each of Object.values(KINDS)) {
        $(each.tab).setAttribute("aria-pressed", each === kind);
    }

    $("new-item").textContent = `New ${noun}`;
    $("order-hint").hidden = kind !== KINDS.projects || items.length < 2;

    $("items").replaceChildren(...items.map((item, index) => {
        const button = document.createElement("button");
        const details = document.createElement("span");
        const row = document.createElement("li");

        button.type = "button";
        button.className = "open";
        button.textContent = nameOf(item);
        if (item.id === current?.id) button.setAttribute("aria-current", "true");
        button.addEventListener("click", () => {
            if (mayDiscard()) open(item);
        });

        details.textContent = stateOf(item);
        button.append(details);
        row.append(button);

        if (kind === KINDS.projects) {
            if (index > 0) row.append(moveButton(item, "up"));
            if (index < items.length - 1) row.append(moveButton(item, "down"));
        }

        return row;
    }));
}

function nameOf(item) {
    return item[kind.fields.title];
}

function stateOf(item) {
    return item.publishedAt
        ? `Published ${formatDate.format(new Date(item.publishedAt))}`
        : "Draft";
}

function moveButton(project, direction) {
    const button = document.createElement("button");

    button.type = "button";
    button.className = "move";
    button.id = `move-${direction}-${project.id}`;
    button.textContent = direction === "up" ? "↑" : "↓";
    button.setAttribute("aria-label", `Move ${project.name} ${direction}`);
    button.addEventListener("click", () => move(project, direction));

    return button;
}

async function move(project, direction) {
    await run("Moving…", async () => {
        const items = [...KINDS.projects.items];
        const from = items.findIndex(({ id }) => id === project.id);

        items.splice(from, 1);
        items.splice(direction === "up" ? from - 1 : from + 1, 0, project);

        try {
            await request("PUT", "admin/projects/order", {
                ids: items.map(({ id }) => id),
            });
        } catch (error) {
            if (error.status !== 409) throw error;

            await loadItems();
            showItems();
            throw new ApiError("The list was changed on another device. Here is the new one.");
        }

        KINDS.projects.items = items;
        showItems();
        showStatus("Moved.");
    });

    // The list was drawn anew, so give the keyboard its place back.
    const other = direction === "up" ? "down" : "up";
    ($(`move-${direction}-${project.id}`) ?? $(`move-${other}-${project.id}`))?.focus();
}


// ---------- Writing ----------

function open(item) {
    current = item;
    fill(textsOf(item));
    localStorage.removeItem(UNSAVED_KEY);
    showStatus("");
    showItems();
}

// The texts of a saved article or project, by the id of their field.
function textsOf(item) {
    return Object.fromEntries(Object.entries(kind.fields)
        // A text field turns every line ending into \n.
        .map(([field, name]) => [field, (item?.[name] ?? "").replace(/\r\n?/g, "\n")]));
}

function fill(texts) {
    for (const field of Object.keys(kind.fields)) $(field).value = texts[field] ?? "";

    const isProject = kind === KINDS.projects;

    $("project-fields").hidden = !isProject;
    $("project-options").open = isProject && OPTIONS.some((field) => $(field).value);
    $("title").placeholder = kind.titlePlaceholder;
    $("content").placeholder = kind.contentPlaceholder;

    showPreview(false);
    showState();
}

function hasUnsavedText() {
    return Object.entries(textsOf(current))
        .some(([field, text]) => $(field).value !== text);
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

    const state = current ? stateOf(current) : `New ${kind.noun}`;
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
        const texts = Object.keys(kind.fields).map((field) => [field, $(field).value]);

        localStorage.setItem(UNSAVED_KEY, JSON.stringify({
            isProject: kind === KINDS.projects,
            id: current?.id,
            version: current?.version,
            ...Object.fromEntries(texts),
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

    if (unsaved.isProject) kind = KINDS.projects;

    const item = kind.items.find(({ id }) => id === unsaved.id);

    // The old version makes the API notice if someone has changed it since.
    current = item ? { ...item, version: unsaved.version } : null;
    fill(unsaved);
    showItems();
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

// Tidies the fields before they are saved.
function tidyFields() {
    if (!$("title").value.trim()) {
        const parts = splitTitle($("content").value);
        if (parts) {
            $("title").value = parts.title;
            $("content").value = parts.content;
        }
    }

    for (const field of Object.keys(kind.fields)) {
        if (field === "content") continue;

        const text = $(field).value.trim();
        $(field).value = field === "project-summary" ? text : text.replace(/\s+/g, " ");
    }

    // People copy "github.com/me/app" as often as the full address.
    for (const field of LINKS) {
        const link = $(field).value;
        if (kind.fields[field] && link && !link.includes(":")) $(field).value = `https://${link}`;
    }
}

function save(published, doneMessage) {
    tidyFields();

    if (kind.required.some((field) => !$(field).value.trim())) {
        showStatus(kind.requiredMessage, true);
        return;
    }

    const texts = Object.entries(kind.fields).map(([field, name]) => [name, $(field).value]);

    run("Saving…", async () => {
        const saved = await send({ ...Object.fromEntries(texts), published });
        if (!saved) return;

        // The text may have changed while saving, and is then still unsaved.
        current = saved;
        onInput();
        keepInList(saved);
        showItems();

        showStatus(doneMessage);
        if (saved.publishedAt) $("status").append(" ", linkTo(saved));
    });
}

// The API lists articles by their last change, and projects in a fixed order.
function keepInList(saved) {
    const index = kind.items.findIndex(({ id }) => id === saved.id);

    if (kind === KINDS.articles) {
        kind.items = [saved, ...kind.items.filter(({ id }) => id !== saved.id)];
    } else if (index === -1) {
        kind.items.push(saved);
    } else {
        kind.items[index] = saved;
    }
}

async function send(item) {
    if (!current) return request("POST", kind.path, item);

    const path = `${kind.path}/${current.id}`;

    try {
        return await request("PUT", path, { ...item, version: current.version });
    } catch (error) {
        if (error.status === 404) {
            current = null;
            showState();
            throw new ApiError(`This ${kind.noun} was deleted. Save again to create it anew.`);
        }

        if (error.status !== 409) throw error;

        if (confirm(`This ${kind.noun} was changed on another device. Replace it with your text?`)) {
            return request("PUT", path, item);
        }

        showStatus("Not saved. Your text is still here.", true);
        return null;
    }
}

function linkTo(item) {
    const link = document.createElement("a");
    link.href = WEBSITE + kind.pageOf(item);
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

// The fields of a project include those of an article.
for (const field of Object.keys(KINDS.projects.fields)) {
    $(field).addEventListener("input", () => {
        showStatus("");
        onInput();
    });
}

// A long title wraps, but it is still a single line of text.
$("title").addEventListener("keydown", (event) => {
    if (event.key !== "Enter") return;

    event.preventDefault();
    $(kind.required[1]).focus();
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
    if (!confirm(`Delete "${nameOf(current)}"? This cannot be undone.`)) return;

    run("Deleting…", async () => {
        const { id } = current;
        await request("DELETE", `${kind.path}/${id}`);

        kind.items = kind.items.filter((item) => item.id !== id);
        open(null);
        showStatus("Deleted.");
    });
});

for (const each of Object.values(KINDS)) {
    $(each.tab).addEventListener("click", () => {
        if (kind === each || !mayDiscard()) return;

        kind = each;
        open(null);
    });
}

$("new-item").addEventListener("click", () => {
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

    // A project keeps its name: the first line is the title of its article.
    const parts = kind === KINDS.projects && $("title").value.trim() ? null : splitTitle(text);

    if (parts) $("title").value = parts.title;
    $("content").value = parts?.content ?? text;
    showPreview(false);
    onInput();
});

// The free server sleeps after 15 minutes without requests, and forgets every
// sign-in. Keep it awake while someone is writing.
setInterval(() => {
    if (Date.now() - lastTyped < KEEP_AWAKE_MS) fetch("auth/me").catch(() => {});
}, KEEP_AWAKE_MS);

run("Loading your articles and projects…", async () => {
    await loadItems();
    restoreUnsavedText();
});
