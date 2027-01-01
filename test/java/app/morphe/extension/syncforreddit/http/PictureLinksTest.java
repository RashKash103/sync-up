package app.morphe.extension.syncforreddit.http;

import java.util.Objects;

import app.morphe.extension.syncforreddit.ui.links.PictureLinks;

/** Offline checks for where the picture is behind a link to one. */
public final class PictureLinksTest {
    private static final String THEIRS = "https://theirs.example/";
    private static int checks;

    public static void main(String[] args) {
        same("https://i.redd.it/abc123.jpeg");
        same("https://preview.redd.it/abc123.png?width=640&s=0a1b");
        same("https://example.com/a.GIF");

        String huge = "https://i.imgur.com/AbCd123h.jpg";
        is("https://i.imgur.com/AbCd123.png", huge);
        is("https://i.imgur.com/AbCd123h.jpg", huge);
        is("https://i.imgur.com/AbCd123.gifv", huge);
        is("https://i.imgur.com/AbCd123.mp4", huge);
        is("https://imgur.com/AbCd123", huge);
        is("https://imgur.com/some-title-words-AbCd123?x=1", huge);
        is("https://imgur.com/r/pics/AbCd123", huge);
        is("https://i.imgur.com/AbCd1.jpg", "https://i.imgur.com/AbCd1h.jpg");
        String album = "https://ap.syncforreddit.com/image?url=imgur-album-rE6KsRD";
        is("https://imgur.com/a/rE6KsRD", album);
        is("https://imgur.com/a/rE6KsRD#0", album);
        is("https://imgur.com/gallery/some-title-rE6KsRD", album);
        is("https://imgur.com/a/rE6KsRD/AbCd123", album);

        String giphy = "https://media.giphy.com/media/xT9IgG50Fb7Mi0/200.gif";
        is("https://giphy.com/gifs/a-funny-cat-xT9IgG50Fb7Mi0", giphy);
        is("https://media.giphy.com/media/xT9IgG50Fb7Mi0/giphy.gif", giphy);
        is("https://giphy.com/gifs/xT9IgG50Fb7Mi0/html5", giphy);

        is("https://www.youtube.com/watch?v=abc", THEIRS);
        is("https://youtu.be/abc", THEIRS);
        is("https://tenor.com/view/cat-1", THEIRS);
        same("https://notyoutube.com/a.png");

        is("https://v.redd.it/abc123", null);
        is("https://example.com/a.mp4?x=1", null);
        same("https://example.com/a.png?from=v.redd.it");
        is(null, THEIRS);
        System.out.println("PictureLinksTest: " + checks + " checks passed");
    }

    private static void same(String link) {
        is(link, link);
    }

    private static void is(String link, String wanted) {
        checks++;
        String got = PictureLinks.pictureOf(link, THEIRS);
        if (!Objects.equals(got, wanted)) {
            throw new AssertionError(link + " gave " + got + ", not " + wanted);
        }
    }
}
