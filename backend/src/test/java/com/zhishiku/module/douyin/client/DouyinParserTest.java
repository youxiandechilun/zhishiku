package com.zhishiku.module.douyin.client;
import com.zhishiku.common.util.JsonUtils;
import org.junit.jupiter.api.Test;
import java.net.URI;
import static org.assertj.core.api.Assertions.assertThat;
class DouyinParserTest {
    private static final String ID = "7696796091257997414";
    @Test void parsesVideoPhotoShareAndModalUrls() {
        for (String url : new String[]{"https://www.douyin.com/video/" + ID,
                "https://www.douyin.com/note/" + ID + "?from=share",
                "https://www.iesdouyin.com/share/video/" + ID + "/",
                "https://www.iesdouyin.com/share/slides/" + ID + "/",
                "https://www.douyin.com/user/test?modal_id=" + ID, ID}) {
            assertThat(DouyinParser.parseAwemeId(url)).as(url).isEqualTo(ID);
        }
        assertThat(DouyinParser.extractUrl("快看这个作品 https://v.douyin.com/abcd/ 复制打开抖音")).isEqualTo("https://v.douyin.com/abcd/");
    }
    @Test void rejectsOtherHostsCredentialsAndInvalidIds() {
        for (String url : new String[]{"https://evil.com/video/" + ID,
                "https://douyin.com.evil.com/video/" + ID,
                "https://douyin.com@127.0.0.1/video/" + ID,
                "http://127.0.0.1/video/" + ID, "https://www.douyin.com/video/abc"}) {
            assertThat(DouyinParser.parseAwemeId(url)).as(url).isNull();
        }
        assertThat(DouyinParser.isDouyinUrl(URI.create("https://v.douyin.com/a/"))).isTrue();
    }
    @Test void parsesImageGalleryAndBgmWithoutVideoObject() {
        var work = JsonUtils.parse("""
            {"images":[{"url_list":["https://img/low-1","https://img/full-1"]},
                       {"url_list":["https://img/full-2"]}],
             "music":{"id_str":"42","title":"示例配乐","author":"音乐作者","duration":30,
                      "play_url":{"url_list":["https://music/sample.mp3"]}}}
            """);
        assertThat(DouyinParser.isImagePost(work)).isTrue();
        assertThat(DouyinParser.mediaUrls(work)).containsExactly("https://img/full-1", "https://img/full-2");
        assertThat(DouyinParser.musicInfo(work).path("title").asText()).isEqualTo("示例配乐");
        assertThat(DouyinParser.musicInfo(work).path("urls").size()).isEqualTo(1);
        assertThat(DouyinParser.musicInfo(JsonUtils.newObject()).path("urls").isEmpty()).isTrue();
    }
}
