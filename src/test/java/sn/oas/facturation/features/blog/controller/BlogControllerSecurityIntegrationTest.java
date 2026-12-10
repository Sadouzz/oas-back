package sn.oas.facturation.features.blog.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import sn.oas.facturation.features.blog.data.entity.BlogComment;
import sn.oas.facturation.features.blog.data.entity.BlogPost;
import sn.oas.facturation.features.blog.dto.BlogPostListResponse;
import sn.oas.facturation.features.blog.service.BlogPostService;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BlogControllerSecurityIntegrationTest {

    private static final String REQUEST_BODY = """
            {"title":"Article test","metaDescription":"Description courte","description":"Contenu test","images":"image.png","category":"Actualités","readTime":"3 min","featured":false}
            """;

    private static final List<Mutation> MUTATIONS = List.of(
            new Mutation(HttpMethod.POST, "/api/blog"),
            new Mutation(HttpMethod.PUT, "/api/blog/1"),
            new Mutation(HttpMethod.DELETE, "/api/blog/1"));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BlogPostService blogPostService;

    private BlogPost post;

    @BeforeEach
    void setUp() {
        post = BlogPost.builder()
                .id(1L)
                .title("Article test")
                .metaDescription("Description courte")
                .datePublication(LocalDateTime.of(2026, 12, 9, 12, 0))
                .description("Contenu test")
                .images("image.png")
                .category("Actualités")
                .readTime("3 min")
                .featured(false)
                .comments(List.of())
                .build();

        when(blogPostService.getAllPosts()).thenReturn(List.of(BlogPostListResponse.from(post, 0)));
        when(blogPostService.getPostById(1L)).thenReturn(post);
        when(blogPostService.getCommentCount(1L)).thenReturn(0L);
        when(blogPostService.createPost(any())).thenReturn(post);
        when(blogPostService.updatePost(anyLong(), any())).thenReturn(post);
        when(blogPostService.addComment(anyLong(), any())).thenReturn(BlogComment.builder()
                .id(2L)
                .content("Commentaire public")
                .authorName("Visiteur")
                .authorEmail("visiteur@example.sn")
                .dateCreation(LocalDateTime.of(2026, 12, 9, 12, 0))
                .build());
    }

    @Test
    void publicReadsAndVisitorCommentsRemainAvailable() throws Exception {
        mockMvc.perform(get("/api/blog")).andExpect(status().isOk());
        mockMvc.perform(get("/api/blog/1"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.comments").doesNotExist());
        mockMvc.perform(post("/api/blog/1/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Commentaire public\",\"authorName\":\"Visiteur\",\"admin\":false}"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.authorEmail").doesNotExist())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.post").doesNotExist());
    }

    @Test
    void anonymousRequestsCannotMutatePosts() throws Exception {
        for (Mutation mutation : MUTATIONS) {
            mockMvc.perform(mutationRequest(mutation)).andExpect(status().is4xxClientError());
        }
    }

    @Test
    void nonEditorRolesCannotMutatePosts() throws Exception {
        for (String role : List.of("CLIENT", "AGENT", "CHEF_ATELIER", "AGENT_MAGASIN")) {
            for (Mutation mutation : MUTATIONS) {
                mockMvc.perform(mutationRequest(mutation).with(user("user@test.sn").roles(role)))
                        .andExpect(status().isForbidden());
            }
        }
    }

    @Test
    void superAgentAndMasterCanMutatePosts() throws Exception {
        for (String role : List.of("SUPER_AGENT", "MASTER")) {
            for (Mutation mutation : MUTATIONS) {
                int expectedStatus = mutation.method() == HttpMethod.DELETE ? 204 : 200;
                mockMvc.perform(mutationRequest(mutation).with(user("admin@test.sn").roles(role)))
                        .andExpect(status().is(expectedStatus));
            }
        }
    }

    private MockHttpServletRequestBuilder mutationRequest(Mutation mutation) {
        MockHttpServletRequestBuilder request = request(mutation.method(), mutation.path());
        if (mutation.method() != HttpMethod.DELETE) {
            request.contentType(MediaType.APPLICATION_JSON).content(REQUEST_BODY);
        }
        return request;
    }

    private record Mutation(HttpMethod method, String path) {}
}
