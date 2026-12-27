# Playbook

How to use the blog, step by step. To set up a new server, see
[deployment.md](deployment.md).

| Open | For |
|---|---|
| [Editor](https://blog-api-8704.onrender.com) | articles and projects |
| [Website](https://hhaaon.github.io/personal-website/) | what visitors see |
| [Render](https://dashboard.render.com) | the server: deploys and logs |
| [Neon](https://console.neon.tech) | the database |

## Publish an article

1. Open the [editor](https://blog-api-8704.onrender.com) on your computer or
   phone and sign in. If nobody has used the blog for a while, the free server
   needs a minute or two to wake up.
2. Choose **New article**. Write a title, then the text in
   [Markdown](#markdown).
3. Choose **Preview** to see the text the way readers will.
4. Choose **Publish**, then **See it on the website** to check the result.

To finish an article another day, choose **Save draft** instead. Only you can
see drafts.

![The editor with a published article](editor.png)

## Change it later

Pick the article in the list on the left (on a phone, at the top), then:

| To | Choose |
|---|---|
| correct it | **Save changes**. Readers see the new text at once. |
| put a draft online | **Publish** |
| take it off the blog | **Unpublish**. It becomes a draft again. |
| remove it for good | **Delete**. This cannot be undone. |

Ctrl+S does the same as **Save draft** or **Save changes**.

Text that is not saved yet stays in your browser. It is back when you open the
editor again, even if your sign-in has ended.

## Your projects

In the editor, choose **Projects**. The list shows the projects of the website's
homepage.

| To | Do this |
|---|---|
| add a project | Choose **New project**, write a name and a summary, then **Publish**. |
| change one | Pick it in the list, then **Save changes**. |
| move one | Use the arrows next to its name. This is saved at once. |
| hide one | **Unpublish** |
| show a large picture | Move the project to the top and fill in **Address of a picture** under **Picture and other options**. Only the first project is shown large. |

An empty line in the summary starts a new paragraph.

### Write an article about a project

1. Pick the project.
2. Write under **Article about the project**, in [Markdown](#markdown). Or choose
   **Open a Markdown file**, for example to start from the project's README.
3. Choose **Preview**, then **Save changes** (or **Publish** for a new project).

The project gets its own page, and the homepage links to it as "Case study".

Knowledge and Knowledge OS link to pages made by hand instead, through **Link to
an article that is already online**. An article that you write here takes the
place of that link.

## Markdown

Copy this into the editor and choose **Preview** to see what each part does:

````markdown
An empty line starts a new paragraph.

## A heading

**Bold**, *italic*, `code` and [a link](https://example.com).

- a point
- another point

1. first step
2. second step

> A quote

```java
int answer = 42;
```

| Plan | Price |
|---|---|
| Free | 0 |
````

Headings start with `##`, because a single `#` stands for the title.

## Add a picture

1. Give the file a short name without spaces, such as `cache-diagram.png`.
2. Open the website's
   [images folder on GitHub](https://github.com/hhaaon/personal-website/upload/main/images),
   drop the picture there and commit it directly to the `main` branch.
3. Put its address into the article, with a description for readers who can't
   see it:

   ```markdown
   ![A diagram of the two caches](https://hhaaon.github.io/personal-website/images/cache-diagram.png)
   ```

## Write in another program

Save the article as a Markdown file (`.md`) with the title in the first line:

```markdown
# My title

The first paragraph.
```

Then choose **Open a Markdown file** in the editor.

On Windows you can also publish without the editor: drop the file on
`Publish article.cmd` in this project's folder and type your password. Dropping
the same file again corrects the article, but it also replaces any changes that
you have made in the editor since.

## Keep a copy

Your articles and projects are stored only in the database, so save a copy now and then:

1. Sign in to the editor.
2. In the same browser, open
   [all articles, drafts included](https://blog-api-8704.onrender.com/admin/posts?size=100)
   (up to 100).
3. Press Ctrl+S and keep the file.
4. Do the same with
   [all projects](https://blog-api-8704.onrender.com/admin/projects).

## When something goes wrong

| You see | Do this |
|---|---|
| The editor does not open, or shows an error | The server is asleep or starting. Wait two minutes and reload. If that does not help, look at **Logs** in [Render](https://dashboard.render.com). |
| "The server is waking up" | Wait. If an error follows, try again after a minute. |
| "Sign in to write", although you were signed in | The free server forgets sign-ins when it sleeps. Sign in again. Your text is still there. |
| "Invalid email or password" | Check for typing mistakes. If you forgot your password, set a new one with the [statement in the deployment guide](deployment.md#3-your-account). |
| "Too many attempts" | Wait as long as the message says. |
| "This account may not publish" | Sign in with your own author account. |
| "This article was changed on another device" | **OK** replaces the other version with your text. **Cancel** saves nothing: copy your text, reload the page and open the article from the list. |
| "This project was changed on another device" | The same as for an article. |
| An article is missing on the blog | Open it in the editor. If it says "Draft", choose **Publish**. |
| A picture is missing | Its address must start with `https://`, and capital letters matter. A new picture needs a few minutes to go online. |

## Change the program

Every change on `main` goes live by itself, so work on a branch and test it
first. Start Docker Desktop, then:

```powershell
git switch main
git pull
git switch -c my-change

# Change the code, then:
mvn clean test
git add src
git commit -m "feat: what changed"
git push -u origin my-change
```

1. Open the link that `git push` prints and create the pull request.
2. Wait for both checks to turn green, then merge.
3. Render builds the new version and switches to it. If that fails, the old
   version stays online.

To go back to an earlier version, open the service in
[Render](https://dashboard.render.com), choose **Deploys** and then
**Rollback**. The free plan keeps earlier versions for seven days. Two things to
know:

- Render then stops deploying by itself. Turn that on again under **Settings**.
- Versions from before the editor show drafts to everyone.

The [README](../README.md#api) describes every request of the API.
