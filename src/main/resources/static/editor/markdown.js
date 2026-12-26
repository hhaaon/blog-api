// The same as renderMarkdown in the website's markdown.js, so that the preview
// shows an article the way readers will see it.

function renderMarkdown(text) {
    const html = marked.parse(text, { gfm: true });

    // Remove anything that could run code or change the page's own look.
    const content = DOMPurify.sanitize(html, {
        RETURN_DOM_FRAGMENT: true,
        USE_PROFILES: { html: true },
        FORBID_TAGS: ["style", "form", "button", "textarea", "select"],
        FORBID_ATTR: ["style", "class", "id"],
    });

    // The article's title is the page's h1, so other headings start at h2.
    if (content.querySelector("h1")) {
        for (const heading of content.querySelectorAll("h1, h2, h3, h4, h5")) {
            const level = Number(heading.tagName[1]) + 1;
            const lower = document.createElement(`h${level}`);
            lower.append(...heading.childNodes);
            heading.replaceWith(lower);
        }
    }

    // Wide tables scroll on their own instead of widening the page.
    for (const table of content.querySelectorAll("table")) {
        const wrapper = document.createElement("div");
        wrapper.className = "table-scroll";
        wrapper.tabIndex = 0;
        table.replaceWith(wrapper);
        wrapper.append(table);
    }

    return content;
}
