import assert from "node:assert/strict";
import { afterEach, test } from "node:test";
import worker from "./index.ts";

const realFetch = globalThis.fetch;
const assets = { ASSETS: { fetch: async () => new Response("page") } };
const page = "https://example.atlassian.net/wiki/spaces/DOC/pages/123/Title";

afterEach(() => {
  globalThis.fetch = realFetch;
});

const ask = (url: string) => {
  const query = new URLSearchParams({ url });
  return worker.fetch(new Request(`https://nthings.dev/api/confluence-adf.json?${query}`), assets);
};

const answer = (response: Response) => {
  const asked: string[] = [];
  globalThis.fetch = async (input) => {
    asked.push(String(input));
    return response;
  };
  return asked;
};

test("returns the title and ADF of a public page", async () => {
  const asked = answer(
    Response.json({ title: "Title", body: { atlas_doc_format: { value: '{"type":"doc"}' } } }),
  );

  const response = await ask(page);

  assert.deepEqual(asked, [
    "https://example.atlassian.net/wiki/api/v2/pages/123?body-format=atlas_doc_format",
  ]);
  assert.deepEqual(await response.json(), { title: "Title", adfJson: '{"type":"doc"}' });
});

test("asks no host but Confluence Cloud", async () => {
  const asked = answer(Response.json({}));

  for (const url of [
    "http://example.atlassian.net/wiki/spaces/DOC/pages/123",
    "https://example.com/wiki/spaces/DOC/pages/123",
    "https://atlassian.net.example.com/wiki/spaces/DOC/pages/123",
    "https://example.atlassian.net/browse/DOC-1",
    "nothing",
  ]) {
    assert.equal((await ask(url)).status, 400, url);
  }
  assert.deepEqual(asked, []);
});

test("says that a page behind a sign-in is not public", async () => {
  answer(new Response(null, { status: 302, headers: { Location: "https://id.atlassian.com" } }));

  const response = await ask(page);

  assert.equal(response.status, 401);
  assert.match(((await response.json()) as { error: string }).error, /requires authentication/);
});

test("leaves every other path to the static files", async () => {
  const response = await worker.fetch(new Request("https://nthings.dev/blog/"), assets);

  assert.equal(await response.text(), "page");
});
