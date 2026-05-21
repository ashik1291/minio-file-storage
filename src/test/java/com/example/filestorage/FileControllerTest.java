package com.example.filestorage;

import com.example.filestorage.controller.FileController;
import com.example.filestorage.exception.FileNotFoundException;
import com.example.filestorage.exception.GlobalExceptionHandler;
import com.example.filestorage.model.FileMetadata;
import com.example.filestorage.service.FileService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Slice test for {@link FileController}. The service is mocked, so MinIO and the
 * database are never contacted. Verifies HTTP behaviour and the exception handler.
 */
class FileControllerTest {

    private MockMvc mockMvc;
    private final FileService service = org.mockito.Mockito.mock(FileService.class);

    FileControllerTest() {
        this.mockMvc = MockMvcBuilders
                .standaloneSetup(new FileController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void upload_returns201WithMetadata() throws Exception {
        UUID id = UUID.randomUUID();
        FileMetadata saved = new FileMetadata(id, id.toString(), "hello.txt",
                "text/plain", 5, Instant.now());
        when(service.store(any())).thenReturn(saved);

        MockMultipartFile file = new MockMultipartFile(
                "file", "hello.txt", "text/plain", "hello".getBytes());

        mockMvc.perform(multipart("/api/files").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.originalFilename").value("hello.txt"));
    }

    @Test
    void download_streamsFileContent() throws Exception {
        UUID id = UUID.randomUUID();
        FileMetadata metadata = new FileMetadata(id, id.toString(), "hello.txt",
                "text/plain", 5, Instant.now());
        when(service.getMetadata(id)).thenReturn(metadata);
        when(service.load(id)).thenReturn(new ByteArrayInputStream("hello".getBytes()));

        mockMvc.perform(get("/api/files/" + id))
                .andExpect(status().isOk())
                .andExpect(content().string("hello"));
    }

    @Test
    void getMetadata_missingId_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.getMetadata(id)).thenThrow(new FileNotFoundException(id));

        mockMvc.perform(get("/api/files/" + id + "/metadata"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void delete_returns204() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(delete("/api/files/" + id))
                .andExpect(status().isNoContent());
    }
}
