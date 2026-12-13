package io.github.samzhu.topplecat.report;

import io.github.samzhu.topplecat.core.ReviewDocument;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.commonmark.Extension;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.Text;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;

final class ReviewMarkdownRenderer {
  private static final List<Extension> EXTENSIONS = List.of(TablesExtension.create());
  private static final Parser PARSER = Parser.builder().extensions(EXTENSIONS).build();
  private static final HtmlRenderer RENDERER =
      HtmlRenderer.builder().extensions(EXTENSIONS).escapeHtml(true).build();

  private ReviewMarkdownRenderer() {}

  static String render(String source, ReviewDocument document, Set<String> acIds) {
    String markdown = source;
    List<ReviewDocument.Link> links =
        document.links().stream()
            .sorted(Comparator.comparingInt(ReviewDocument.Link::start))
            .toList();
    if (validOffsets(markdown, links)) {
      List<String> markers = new ArrayList<>(java.util.Collections.nCopies(links.size(), ""));
      String markerPrefix = "\uE000TOPPLECATLINK-";
      while (markdown.contains(markerPrefix)) markerPrefix += "-";
      StringBuilder prepared = new StringBuilder(markdown);
      for (int index = links.size() - 1; index >= 0; index--) {
        ReviewDocument.Link link = links.get(index);
        String marker = markerPrefix + index + "\uE001";
        markers.set(index, marker);
        prepared.replace(link.start(), link.end(), marker);
      }
      Map<String, ReviewDocument.Link> replacements = new LinkedHashMap<>();
      for (int index = 0; index < links.size(); index++) {
        replacements.put(markers.get(index), links.get(index));
      }
      markdown = prepared.toString();
      Node documentNode = PARSER.parse(markdown);
      removeNonLocalLinks(documentNode);
      replaceMarkers(documentNode, replacements, acIds);
      return RENDERER.render(documentNode);
    }
    Node documentNode = PARSER.parse(markdown);
    removeNonLocalLinks(documentNode);
    return RENDERER.render(documentNode);
  }

  private static void replaceMarkers(
      Node parent, Map<String, ReviewDocument.Link> replacements, Set<String> acIds) {
    for (Node node = parent.getFirstChild(); node != null; ) {
      Node next = node.getNext();
      if (node instanceof Text text) {
        String literal = text.getLiteral();
        int cursor = 0;
        boolean changed = false;
        for (var entry : replacements.entrySet()) {
          int start = literal.indexOf(entry.getKey(), cursor);
          if (start < 0) continue;
          insertText(node, literal.substring(cursor, start));
          ReviewDocument.Link reviewLink = entry.getValue();
          Node replacement;
          if (acIds.contains(reviewLink.acId())) {
            Link link = new Link("#review-" + reviewLink.acId(), null);
            link.appendChild(new Text(reviewLink.label()));
            replacement = link;
          } else {
            replacement = new Text(reviewLink.label());
          }
          node.insertBefore(replacement);
          cursor = start + entry.getKey().length();
          changed = true;
        }
        if (changed) {
          insertText(node, literal.substring(cursor));
          node.unlink();
        }
      } else {
        replaceMarkers(node, replacements, acIds);
      }
      node = next;
    }
  }

  private static void insertText(Node before, String value) {
    if (!value.isEmpty()) before.insertBefore(new Text(value));
  }

  private static boolean validOffsets(String source, List<ReviewDocument.Link> links) {
    int end = 0;
    for (ReviewDocument.Link link : links) {
      if (link.start() < end
          || link.start() < 0
          || link.end() <= link.start()
          || link.end() > source.length()
          || link.label() == null) return false;
      end = link.end();
    }
    return true;
  }

  private static void removeNonLocalLinks(Node parent) {
    for (Node node = parent.getFirstChild(); node != null; ) {
      removeNonLocalLinks(node);
      Node next = node.getNext();
      if (node instanceof Image || (node instanceof Link link && !isLocal(link.getDestination()))) {
        while (node.getFirstChild() != null) {
          Node child = node.getFirstChild();
          child.unlink();
          node.insertBefore(child);
        }
        node.unlink();
      }
      node = next;
    }
  }

  private static boolean isLocal(String destination) {
    if (destination == null || destination.isBlank()) return true;
    String value = destination.trim();
    return value.startsWith("#") && !value.chars().anyMatch(Character::isISOControl);
  }
}
