package com.example.help_bridge.ai;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MimeTypeUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:photo-analysis;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.ai.google.genai.api-key=",
        "security.jwt.secret=test-secret-test-secret-test-secret-0123456789"
})
@AutoConfigureMockMvc
@Transactional
class PhotoAnalysisIntegrationTest {
    private static final String API = "/api/ai/analyses";
    private static final String WEB = "/my/ai/analyses";
    private static final RequestPostProcessor VERA = user("VOLUNTEER:vera@ai.test").roles("VOLUNTEER");
    private static final RequestPostProcessor OLEH = user("VOLUNTEER:oleh@ai.test").roles("VOLUNTEER");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean(answers = Answers.CALLS_REAL_METHODS)
    private ChatModel model;

    @BeforeEach
    void createVolunteers() {
        jdbc.sql("""
                insert into funds (id, fund_name, edrpou, bank_detail, registered_address, actual_address,
                                   phone_number, corp_email, website, status)
                values (101, 'Fund', '12345678', 'UA00', 'K', 'K', '+380501112233',
                        'fund@ai.test', 'https://fund.test', 'APPROVED')
                """).update();
        jdbc.sql("""
                insert into volunteers (id, fund_id, first_name, last_name, email, phone, status)
                values (101, 101, 'Vera', 'Test', 'vera@ai.test', '+380671112233', 'ACTIVE'),
                       (102, 101, 'Oleh', 'Test', 'oleh@ai.test', '+380671112234', 'ACTIVE')
                """).update();
    }

    @Test
    void sendsPhotoToChatModelAndPersistsStructuredResult() throws Exception {
        successfulModelResponse();
        var file = png("proof.png");

        mvc.perform(multipart(API).file(file).with(VERA))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("proof.png"))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.result.clarity").value("CLEAR"))
                .andExpect(jsonPath("$.processedAt").exists());

        var prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(model).call(prompt.capture());
        assertThat(prompt.getValue().getUserMessage().getMedia()).singleElement().satisfies(media -> {
            assertThat(media.getMimeType()).isEqualTo(MimeTypeUtils.IMAGE_PNG);
            assertThat(media.getData()).isEqualTo(file.getBytes());
        });
        assertThat(jdbc.sql("select description from ai_photo_analyses where volunteer_id = 101")
                .query(String.class).single()).isEqualTo("Видно коробки");
    }

    @Test
    void savesFallbackWhenModelThrowsOrReturnsInvalidContent() throws Exception {
        when(model.call(any(Prompt.class)))
                .thenThrow(new IllegalStateException("Provider unavailable"))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("Invalid output")))));

        for (String name : List.of("retry-later.png", "invalid-response.png")) {
            mvc.perform(multipart(API).file(png(name)).with(VERA))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("FALLBACK"))
                    .andExpect(jsonPath("$.result.clarity").value("UNKNOWN"));
        }
        assertThat(jdbc.sql("select status from ai_photo_analyses where volunteer_id = 101")
                .query(String.class).list()).containsExactly("FALLBACK", "FALLBACK");
    }

    @Test
    void rejectsInvalidFilesBeforeCallingModel() throws Exception {
        var impostor = new MockMultipartFile("file", "proof.png", "image/png", new byte[]{1, 2, 3});
        var empty = new MockMultipartFile("file", "empty.png", "image/png", new byte[0]);
        for (var file : List.of(impostor, empty)) {
            mvc.perform(multipart(API).file(file).with(VERA)).andExpect(status().isBadRequest());
        }
        verifyNoInteractions(model);
        assertThat(jdbc.sql("select count(*) from ai_photo_analyses").query(Long.class).single()).isZero();
    }

    @Test
    void returnsOnlyCurrentVolunteersHistoryInNewestFirstOrder() throws Exception {
        successfulModelResponse();
        mvc.perform(multipart(API).file(png("first.png")).with(VERA)).andExpect(status().isCreated());
        mvc.perform(multipart(API).file(png("other.png")).with(OLEH)).andExpect(status().isCreated());
        mvc.perform(multipart(API).file(png("latest.png")).with(VERA)).andExpect(status().isCreated());

        mvc.perform(get(API).param("size", "1").with(VERA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].fileName").value("latest.png"));
        mvc.perform(get(API).param("size", "1").param("page", "1").with(VERA))
                .andExpect(jsonPath("$.content[0].fileName").value("first.png"));
        mvc.perform(get(API).with(OLEH))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].fileName").value("other.png"));
        mvc.perform(get(API).param("page", "2147483647").with(VERA)).andExpect(status().isBadRequest());
        mvc.perform(get(API).with(user("admin").roles("SYSTEM_ADMIN"))).andExpect(status().isForbidden());
    }

    @Test
    void volunteerCanAnalyzeFromTheMultipartWebForm() throws Exception {
        successfulModelResponse();
        mvc.perform(multipart(WEB).file(png("web.png")).with(VERA).with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
        mvc.perform(multipart(WEB).file(png("web.png")).with(VERA).with(csrf()))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get(WEB).with(VERA).accept("text/html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("web.png")));
    }

    private void successfulModelResponse() {
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(
                new AssistantMessage("""
                        {"description":"Видно коробки","clarity":"CLEAR","recommendation":""}
                        """)))));
    }

    private static MockMultipartFile png(String name) throws IOException {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new MockMultipartFile("file", name, "image/png", bytes.toByteArray());
    }
}
