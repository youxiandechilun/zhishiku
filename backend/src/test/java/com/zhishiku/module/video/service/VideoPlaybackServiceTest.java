package com.zhishiku.module.video.service;

import com.zhishiku.common.exception.BizException;
import com.zhishiku.common.util.JsonUtils;
import com.zhishiku.module.creator.entity.Creator;
import com.zhishiku.module.creator.mapper.CreatorMapper;
import com.zhishiku.module.douyin.client.*;
import com.zhishiku.module.track.mapper.TrackMapper;
import com.zhishiku.module.video.dto.VideoImportDTO;
import com.zhishiku.module.video.entity.Video;
import com.zhishiku.module.video.mapper.VideoMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import java.io.*;
import java.net.http.*;
import java.util.*;
import java.util.function.Function;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class VideoPlaybackServiceTest {
    final VideoMapper videos = mock(VideoMapper.class);
    final CreatorMapper creators = mock(CreatorMapper.class);
    final TrackMapper tracks = mock(TrackMapper.class);
    final VideoIngestService ingest = mock(VideoIngestService.class);
    final DouyinAccountPool accounts = mock(DouyinAccountPool.class);
    final DouyinHttp http = mock(DouyinHttp.class);
    final VideoPlaybackService service = new VideoPlaybackService(videos, creators, tracks, ingest, accounts, http);
    final String id = "7696796091257997414";
    Video video(boolean image) {
        Video v = new Video(); v.setId(3L); v.setCreatorId(1L); v.setAwemeId(id); v.setImagePost(image);
        v.setMediaUrls("[\"https://media/one\",\"https://media/two\"]");
        v.setMusicInfo("{\"title\":\"原声\",\"urls\":[\"https://music/one\"]}");
        when(videos.selectById(3L)).thenReturn(v);
        return v;
    }
    @SuppressWarnings("unchecked")
    HttpResponse<InputStream> response() {
        HttpResponse<InputStream> r = mock(HttpResponse.class);
        when(r.statusCode()).thenReturn(206);
        when(r.headers()).thenReturn(HttpHeaders.of(Map.of("Content-Type",List.of("video/mp4"),
                "Content-Range",List.of("bytes 0-3/100"),"Content-Length",List.of("4")), (a,b)->true));
        when(r.body()).thenReturn(new ByteArrayInputStream(new byte[]{1,2,3,4}));
        return r;
    }
    @Test void previewsUnanalyzedVideoWithRangeWithoutDownloadingOrLoggingIn() throws Exception {
        Video v = video(false); v.setAnalysisStatus("none"); v.setLocalPath("");
        var upstream = response();
        when(http.openMedia(anyList(), eq("bytes=0-3"))).thenReturn(upstream);
        MockHttpServletResponse output = new MockHttpServletResponse();
        service.stream(3L,"video",0,"bytes=0-3",output);
        assertThat(output.getStatus()).isEqualTo(206);
        assertThat(output.getHeader("Content-Range")).isEqualTo("bytes 0-3/100");
        assertThat(output.getContentAsByteArray()).containsExactly(1,2,3,4);
        verify(http, never()).download(anyList(),any(),anyLong());
        verifyNoInteractions(accounts,ingest);
    }
    @Test void streamsOneGalleryImageOrItsMusic() throws Exception {
        video(true);
        var first = response();
        var second = response();
        when(http.openMedia(anyList(),isNull())).thenReturn(first, second);
        service.stream(3L,"image",1,null,new MockHttpServletResponse());
        verify(http).openMedia(List.of("https://media/two"),null);
        service.stream(3L,"music",0,null,new MockHttpServletResponse());
        verify(http).openMedia(List.of("https://music/one"),null);
        assertThat(service.playback(3L,false)).containsEntry("imageCount",2)
                .containsEntry("shareUrl","https://www.douyin.com/note/"+id);
    }
    @Test void rejectsInvalidMediaTypesBeforeOpeningRemoteUrl() {
        assertThatThrownBy(()->service.stream(3L,"file",0,null,new MockHttpServletResponse())).isInstanceOf(BizException.class);
        verifyNoInteractions(http);
    }
    @Test void duplicateShareImportKeepsActualAuthorAndReturnsExistingWork() {
        Video v = video(false);
        Creator creator = new Creator(); creator.setId(1L); creator.setSecUserId("author-sec");
        var work = JsonUtils.parse("{\"aweme_id\":\""+id+"\",\"author\":{\"sec_uid\":\"author-sec\"}}");
        when(http.resolveAwemeId(anyString())).thenReturn(id);
        when(accounts.execute(isNull(),any())).thenReturn(work);
        when(creators.selectBySecUserId("author-sec")).thenReturn(creator);
        when(ingest.save(1L,work)).thenReturn(v);
        VideoImportDTO dto = new VideoImportDTO(); dto.setUrl("share text");
        assertThat(service.importWork(dto)).isEqualTo(3L);
        verify(creators,never()).insert(any());
        verify(ingest).save(1L,work);
    }
}
