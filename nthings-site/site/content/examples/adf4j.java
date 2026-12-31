// What the examples of the adf4j documentation use without declaring it: their input, and the
// services of the application around them. The site compiles them with this file.

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.markdown.AdfToMarkdown;
import dev.nthings.adf4j.markdown.MarkdownResult;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.metadata.ExcerptIncludeReference;
import dev.nthings.adf4j.options.AttachmentEntry;
import dev.nthings.adf4j.options.PageLink;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Map;

class Surroundings {
  String adfJson;
  String sourceAdf;
  String sourceTitle;
  String title;
  List<AttachmentEntry> pageAttachments;
  Map<String, PageLink> pageLinks;
  List<Page> pages;
  List<Person> people;
  Issue issue;

  AdfToMarkdown converter;
  AdfToMarkdown plainConverter;
  AdfToMarkdown styledConverter;
  ParseResult parsed;
  AdfDocument doc;
  AdfDocument document;
  MarkdownResult result;

  Log log;
  Wiki wiki;
  Hierarchy myHierarchy;
  Storage myStorage;

  record Page(String id, String title, List<AttachmentEntry> attachments, String adfJson) {}

  record Issue(
      String summary,
      String description,
      List<Comment> comments,
      Map<String, String> attachmentUrls) {}

  record Comment(String author, String body) {}

  record Person(String name, String role) {}

  record Descendant(int depth, String title, String id) {}

  interface Log {
    void warn(String message, Object... arguments);
  }

  interface Wiki {
    String url(String pageId);

    String relativeUrl(String fromPageId, String pageId);

    Page page(String title);

    ExcerptDefinition excerpt(ExcerptIncludeReference reference);
  }

  interface Hierarchy {
    List<Descendant> descendants(String root, String currentPageId, int levels);
  }

  interface Storage {
    Map<String, String> fetchAll(List<String> fileIds);
  }
}
