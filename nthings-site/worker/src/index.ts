import {
  type ConfluencePageResponse,
  confluencePageApiUrl,
  extractAdfJson,
  friendlyConfluenceError,
  parseConfluencePageUrl,
} from "./confluence.ts";

type Env = { ASSETS: { fetch(request: Request): Promise<Response> } };

const TIMEOUT_MS = 10_000;

const refuse = (error: string, status: number) => {
  return Response.json({ error }, { status });
};

/** The ADF body of the public Confluence page that `?url=` names. */
export async function confluenceAdf(url: URL): Promise<Response> {
  const pageUrl = url.searchParams.get("url");
  if (!pageUrl) return refuse("Missing url query parameter.", 400);
  const parsed = parseConfluencePageUrl(pageUrl);
  if (!parsed.ok) return refuse(parsed.error, 400);

  let response: Response;
  try {
    response = await fetch(confluencePageApiUrl(parsed.origin, parsed.pageId), {
      headers: { Accept: "application/json" },
      redirect: "manual",
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
  } catch {
    return refuse("Could not reach Confluence. Check the URL and try again.", 502);
  }
  if (!response.ok) {
    // A redirect leads to a sign-in page: the page is not public.
    const status = response.status >= 400 ? response.status : 401;
    return refuse(friendlyConfluenceError(status), status);
  }

  let page: ConfluencePageResponse;
  try {
    page = (await response.json()) as ConfluencePageResponse;
  } catch {
    return refuse("Confluence returned an invalid response.", 502);
  }
  const adfJson = extractAdfJson(page);
  if (!adfJson) return refuse("Page body does not include Atlas Doc Format (ADF) content.", 422);
  return Response.json({ title: page.title ?? "Untitled page", adfJson });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname !== "/api/confluence-adf.json") return env.ASSETS.fetch(request);
    if (request.method !== "GET") {
      return new Response(null, { status: 405, headers: { Allow: "GET" } });
    }
    return confluenceAdf(url);
  },
};
