---
title: "nthings.dev"
description: "This site: typed Java that publishes static pages, and runs in some of them."
repository: "https://github.com/thiagogcm/nthings.dev"
website: "https://nthings.dev"
order: 1
tags: [ "Java", "WebAssembly", "Cloudflare" ]
---

nthings.dev keeps the website separate from the projects it documents. Project repositories remain the source of truth for their own pages and posts; this site assembles them into one publication during the build.

The build is a Java program. Pages, components and styles are typed Java compiled by Tessera into HTML and CSS, so a broken link, a missing asset or a color pair with too little contrast fails the build.

## Content stays with the project

Each contributing repository has a documentation directory with a project page, optional long-form pages and posts, assets, and optional publication metadata. A central manifest tells the build which repositories to read.

```mermaid
flowchart LR
    repos["Project repositories"] --> library["Library"]
    library --> pages["Pages in Java"]
    pages --> tessera["Tessera compiler"]
    lab["Lab in Java"] --> image["Native Image for WebAssembly"]
    image --> tessera
    tessera --> site["Static site"]
```

Before the site renders, the build:

1. reads each repository from Git, without a checkout, at the commit the page then names;
2. validates required metadata and declared page order;
3. turns links between files into links between pages, and links to other files into links to the repository at that commit;
4. lays out every Mermaid diagram and draws it as SVG; and
5. counts the commits behind the traces on the front page.

An invalid source stops the build. It does not silently publish an incomplete project.

## Java in the page

The [adf4j bench](/projects/adf4j/demo/) is one Java class with two lives. The build renders it as plain markup, so the page is complete before any script runs. Pressing its button downloads the same class and the adf4j library, compiled to WebAssembly, and they take over the markup in place. No JavaScript was written for it.

The [search page](/search/) does the same with Apache Lucene. The build indexes every section and public type, and shows the answer to one query. Pressing the button brings the library itself, which then answers any other and shows why each result is there. Lucene also picks the related sections at the end of a page, while the site is built.

## The edge

Cloudflare serves the static files. A small Worker handles the one request that needs a server: it reads the ADF of a public Confluence page for the bench. The endpoint accepts only HTTPS Confluence Cloud wiki URLs, extracts the numeric page ID, and returns that page's body. The conversion happens in the browser.
