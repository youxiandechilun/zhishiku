package com.zhishiku.module.douyin.controller;

import com.zhishiku.common.exception.GlobalExceptionHandler;
import com.zhishiku.module.douyin.dto.LoginInputDTO;
import com.zhishiku.module.douyin.service.DouyinAccountService;
import com.zhishiku.module.douyin.vo.*;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DouyinLoginControllerTest {
    DouyinAccountService accounts;
    MockMvc mvc;
    MockHttpSession owner;
    @BeforeEach void setup() {
        accounts = mock(DouyinAccountService.class);
        mvc = MockMvcBuilders.standaloneSetup(new DouyinAccountController(accounts))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        owner = new MockHttpSession();
    }

    @Test void statusFramesInputAndCancelUseTheSameHttpSessionAndDisableCaching() throws Exception {
        when(accounts.startLogin(owner.getId())).thenReturn(new LoginStatusVO("login-a", "starting", "准备中", null, null, false, 1));
        when(accounts.loginStatus(owner.getId(), "login-a")).thenReturn(new LoginStatusVO("login-a", "verifying", "手动验证", null, null, true, 1));
        when(accounts.loginFrame(owner.getId(), "login-a")).thenReturn(new LoginFrameVO(2, 1, 400, 300, "data:image/jpeg;base64,AQ==", 0, ""));
        mvc.perform(post("/api/accounts/login").session(owner)).andExpect(jsonPath("$.data.sessionId").value("login-a"));
        mvc.perform(get("/api/accounts/login/login-a").session(owner)).andExpect(header().string("Cache-Control", "no-store, private"))
                .andExpect(jsonPath("$.data.status").value("verifying"));
        mvc.perform(get("/api/accounts/login/login-a/frame").session(owner)).andExpect(header().string("Cache-Control", "no-store, private"))
                .andExpect(jsonPath("$.data.viewId").value(1));
        mvc.perform(post("/api/accounts/login/login-a/input").session(owner).contentType(MediaType.APPLICATION_JSON)
                .content("{\"viewId\":1,\"sequence\":1,\"actions\":[{\"type\":\"down\",\"x\":0.2,\"y\":0.3}]}"))
                .andExpect(jsonPath("$.code").value(200));
        verify(accounts).loginInput(eq(owner.getId()), eq("login-a"), any(LoginInputDTO.class));
        mvc.perform(delete("/api/accounts/login/login-a").session(owner)).andExpect(jsonPath("$.code").value(200));
        verify(accounts).cancelLogin(owner.getId(), "login-a");
    }

    @Test void malformedOrOversizedControlInputIsRejectedBeforeItReachesTheBrowser() throws Exception {
        for (String invalid : new String[]{
                "{\"viewId\":0,\"sequence\":1,\"actions\":[]}",
                "{\"viewId\":1,\"sequence\":1,\"actions\":[{\"type\":\"evaluate\",\"x\":0.2,\"y\":0.3}]}",
                "{\"viewId\":1,\"sequence\":1,\"actions\":[{\"type\":\"down\",\"x\":-1,\"y\":0.3}]}"}) {
            mvc.perform(post("/api/accounts/login/login-a/input").session(owner).contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(jsonPath("$.code").value(500));
        }
        verifyNoInteractions(accounts);
    }
}
