package com.learning.supportagent.email;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** Turns email content into short, readable text for people and for the AI model. */
public final class EmailTextCleaner {

    /** Marks a line break while jsoup joins the text; a character that real emails do not use. */
    private static final String LINE_BREAK = "\uE000";

    private EmailTextCleaner() {
    }

    /**
     * Converts HTML to plain text: removes tags, code and hidden text, and keeps line breaks.
     *
     * <p>Hidden text is removed because an engineer cannot see it but an AI model would read it, so
     * it could be used to give the model secret instructions. This catches the common ways to hide
     * text, not every possible one.
     *
     * @param html HTML of the email; may be empty
     * @return readable text; empty if there is none
     */
    public static String htmlToText(String html) {
        Document document = Jsoup.parse(html);
        document.select("script, style, head, [hidden]").remove();
        for (Element element : document.select("[style]")) {
            String style = element.attr("style").toLowerCase().replace(" ", "");
            if (style.contains("display:none") || style.contains("visibility:hidden")) {
                element.remove();
            }
        }

        // jsoup puts all text on one line, so mark where the lines ended.
        document.select("br").forEach(br -> br.after(LINE_BREAK));
        document.select("p, div, li, tr, h1, h2, h3, h4, h5, h6")
                .forEach(block -> block.appendText(LINE_BREAK));
        return clean(document.text().replace(LINE_BREAK, "\n"));
    }

    /**
     * Tidies plain text: removes invisible characters, extra spaces and extra empty lines.
     *
     * @param text any text; may be empty
     * @return the same words with simple spacing
     */
    public static String clean(String text) {
        return text
                .replace("\r\n", "\n")
                .replace("\0", "")                               // PostgreSQL cannot store it
                .replaceAll("[\\u200B\\uFEFF\\u00AD\\u034F]", "") // invisible characters
                .replaceAll("[ \\t\\u00A0]+", " ")                // several spaces become one
                .replaceAll(" ?\\n ?", "\n")                      // no spaces around line ends
                .replaceAll("\\n{3,}", "\n\n")                    // at most one empty line
                .strip();
    }
}
