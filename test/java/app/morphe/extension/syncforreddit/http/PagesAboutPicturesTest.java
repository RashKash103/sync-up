package app.morphe.extension.syncforreddit.http;

import app.morphe.extension.syncforreddit.ui.links.PagesAboutPictures;

/** Offline checks for telling a page given a picture's address from the picture itself. */
public final class PagesAboutPicturesTest {
    private static int checks;

    public static void main(String[] args) {
        String picture = "https://i.redd.it/abc123.jpeg";
        // What a reverse image search bot writes under a post.
        page("https://www.google.com/searchbyimage?image_url=" + picture);
        page("https://saucenao.com/search.php?url=" + picture);
        page("https://lens.google.com/uploadbyurl?url=" + picture + "&hl=en");
        page("https://iqdb.org/?url=" + picture);
        page("https://yandex.com/images/search?rpt=imageview&url=" + picture);
        page("https://tineye.com/search?url=" + picture);
        page("https://www.bing.com/images/search?view=detailv2&iss=sbi&q=imgurl:" + picture);
        page("https://tineye.com/search?url=https%3A%2F%2Fi.redd.it%2Fabc123.jpeg");

        // Pictures, however long their queries.
        media(picture);
        media("https://preview.redd.it/abc123.jpeg?width=640&format=pjpg&auto=webp&s=0a1b");
        media("https://example.com/a.png?from=https://example.com/page");
        media("https://external-preview.redd.it/abc?url=https://example.com/a.jpg");
        // Servers that hand back the picture whose address they are given.
        media("https://external-content.duckduckgo.com/iu/?u=https://i.imgur.com/abc.png");
        media("https://wsrv.nl/?url=https://example.com/a.jpg");
        media("https://example.com/_next/image?url=https%3A%2F%2Fexample.com%2Fa.jpg&w=640");
        media("https://ap.syncforreddit.com/image?url=https://imgur.com/abc");
        // A mirror's own media, whose address says so.
        media("https://mirror.example/x?url=https%3A%2F%2Fcdn.example%2Fa&sync-up=.jpg");
        // A page carrying no address at all is none of this one's business.
        media("https://www.youtube.com/watch?v=abc123");
        media("https://example.com/page");
        media("");
        media(null);
        System.out.println("PagesAboutPicturesTest: " + checks + " checks passed");
    }

    private static void page(String address) {
        check(address, true);
    }

    private static void media(String address) {
        check(address, false);
    }

    private static void check(String address, boolean wanted) {
        checks++;
        if (PagesAboutPictures.is(address) != wanted) {
            throw new AssertionError(address + " should " + (wanted ? "" : "not ") + "be a page");
        }
    }
}
