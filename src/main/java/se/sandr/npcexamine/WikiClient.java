package se.sandr.npcexamine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

final class WikiClient
{
    private static final String HOST = "oldschool.runescape.wiki";
    private static final HttpUrl BASE = HttpUrl.get("https://" + HOST);
    private static final HttpUrl API = BASE.newBuilder().addPathSegment("api.php").build();
    private static final String AGENT = "NpcExaminePopup/0.1.0 (https://github.com/Dextiz/npc-examine-popup)";
    private static final int ARTICLE_LIMIT = 8_000_000;
    private static final int ICON_LIMIT = 192_000;
    private static final int NPC_IMAGE_LIMIT = 768_000;
    private final OkHttpClient http;

    WikiClient(OkHttpClient http)
    {
        this.http = http.newBuilder().cookieJar(CookieJar.NO_COOKIES)
            .followRedirects(false).followSslRedirects(false).callTimeout(12, TimeUnit.SECONDS).build();
    }

    static URI lookupUrl(int id, String name)
    {
        return lookupUrl(id, name, false);
    }

    static URI lookupUrl(int id, String name, boolean chest)
    {
        return BASE.newBuilder().addPathSegments("w/Special:Lookup").addQueryParameter("type", chest ? "object" : "npc")
            .addQueryParameter("id", Integer.toString(id)).addQueryParameter("name", name).build().uri();
    }

    Call fetch(int id, String name, int level, Consumer<NpcData> result)
    {
        HttpUrl url = HttpUrl.get(lookupUrl(id, name, level == 0));
        return enqueue(request(url, "text/html"), (call, first) -> readArticle(call, first, id, level), result);
    }

    private NpcData readArticle(Call original, Response lookup, int id, int level) throws IOException
    {
        if (lookup.isRedirect())
        {
            HttpUrl source = redirectTarget(original, lookup);
            HttpUrl contentUrl = articleContentUrl(source);
            if (contentUrl != null)
            {
                lookup.close();
                try (Response content = http.newCall(request(contentUrl, "application/json")).execute())
                {
                    if (content.code() == 429 || original.isCanceled())
                    {
                        return null;
                    }
                    NpcData data = parseContent(original, content, source, id, level);
                    if (data != null)
                    {
                        return data;
                    }
                }
                catch (IOException error)
                {
                    // The normal Wiki view can still be available when the API fails.
                }
                if (original.isCanceled())
                {
                    return null;
                }
                try (Response article = http.newCall(request(source, "text/html")).execute())
                {
                    return parseArticle(original, article, id, level);
                }
            }
        }
        return parseArticle(original, lookup, id, level);
    }

    private NpcData parseArticle(Call original, Response initial, int id, int level) throws IOException
    {
        try (Response article = followRedirects(original, initial))
        {
            ResponseBody body = readableBody(original, article, ARTICLE_LIMIT);
            return body == null ? null : WikiArticleParser.parse(article.request().url().uri(), body.string(), id, level);
        }
    }

    private static NpcData parseContent(Call original, Response response, HttpUrl source, int id, int level)
    {
        try
        {
            ResponseBody body = readableBody(original, response, ARTICLE_LIMIT);
            if (body != null)
            {
                JsonObject reply = new JsonParser().parse(body.charStream()).getAsJsonObject();
                JsonObject parse = reply.getAsJsonObject("parse");
                JsonElement html = parse == null ? null : parse.get("text");
                if (html != null && html.isJsonPrimitive() && html.getAsJsonPrimitive().isString())
                {
                    return WikiArticleParser.parse(source.uri(), html.getAsString(), id, level);
                }
            }
        }
        catch (RuntimeException | IOException error)
        {
            // Fall back to the article if the API reply does not contain usable article markup.
        }
        return null;
    }

    private static HttpUrl articleContentUrl(HttpUrl source)
    {
        String path = source.encodedPath();
        if (!path.startsWith("/w/") || source.query() != null || source.pathSegments().size() < 2)
        {
            return null;
        }
        String title = String.join("/", source.pathSegments().subList(1, source.pathSegments().size()));
        if (title.isBlank() || title.regionMatches(true, 0, "Special:", 0, 8))
        {
            return null;
        }
        return API.newBuilder().addQueryParameter("action", "parse").addQueryParameter("page", title)
            .addQueryParameter("prop", "text").addQueryParameter("redirects", "1")
            .addQueryParameter("disabletoc", "1").addQueryParameter("disableeditsection", "1")
            .addQueryParameter("format", "json").addQueryParameter("formatversion", "2").build();
    }

    void fetchIcon(String path, Consumer<BufferedImage> result)
    {
        fetchImage(path, ICON_LIMIT, result);
    }

    void fetchNpcImage(String path, Consumer<BufferedImage> result)
    {
        fetchImage(path, NPC_IMAGE_LIMIT, result);
    }

    private void fetchImage(String path, int limit, Consumer<BufferedImage> result)
    {
        HttpUrl url = BASE.resolve(path);
        if (!isWiki(url) || !url.encodedPath().startsWith("/images/"))
        {
            result.accept(null);
            return;
        }
        enqueue(request(url, "image/png,image/jpeg,image/gif"), (original, first) ->
        {
            try (Response response = followRedirects(original, first))
            {
                ResponseBody body = readableBody(original, response, limit);
                if (body != null)
                {
                    try (ByteArrayInputStream bytes = new ByteArrayInputStream(body.bytes()))
                    {
                        return ImageIO.read(bytes);
                    }
                }
                return null;
            }
        }, result);
    }

    private static Request request(HttpUrl url, String accept)
    {
        return new Request.Builder().url(url).header("User-Agent", AGENT).header("Accept", accept).build();
    }

    private static ResponseBody readableBody(Call original, Response response, int limit) throws IOException
    {
        ResponseBody body = response.body();
        return !original.isCanceled() && response.isSuccessful() && body != null && body.contentLength() <= limit
            && !body.source().request(limit + 1L) && !original.isCanceled() ? body : null;
    }

    private <T> Call enqueue(Request request, Reader<T> reader, Consumer<T> result)
    {
        Call call = http.newCall(request);
        call.enqueue(new Callback()
        {
            @Override
            public void onFailure(Call ignored, IOException error)
            {
                result.accept(null);
            }

            @Override
            public void onResponse(Call original, Response first)
            {
                T parsed = null;
                try (Response response = first)
                {
                    if (!original.isCanceled())
                    {
                        parsed = reader.read(original, response);
                    }
                }
                catch (RuntimeException | IOException error)
                {
                    // A missing article or unreadable response is surfaced by the popup.
                }
                result.accept(parsed);
            }
        });
        return call;
    }

    private Response followRedirects(Call original, Response response) throws IOException
    {
        for (int i = 0; i < 5 && response.isRedirect(); i++)
        {
            Request previous = response.request();
            HttpUrl next;
            try (Response redirect = response)
            {
                next = redirectTarget(original, redirect);
            }
            response = http.newCall(previous.newBuilder().url(next).build()).execute();
        }
        return response;
    }

    private static HttpUrl redirectTarget(Call original, Response response) throws IOException
    {
        String location = response.header("Location");
        HttpUrl next = location == null ? null : response.request().url().resolve(location);
        if (!isWiki(next) || original.isCanceled())
        {
            throw new IOException("Unexpected Wiki redirect.");
        }
        return next;
    }

    private static boolean isWiki(HttpUrl url)
    {
        return url != null && url.isHttps() && url.host().equals(HOST) && url.port() == 443;
    }

    private interface Reader<T>
    {
        T read(Call original, Response first) throws IOException;
    }
}
