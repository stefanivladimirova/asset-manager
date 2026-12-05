package bg.assetmanager.service.server;

import bg.assetmanager.domain.server.PhysicalServer;
import bg.assetmanager.domain.server.ServerDocument;
import bg.assetmanager.domain.user.User;
import bg.assetmanager.repository.server.ServerDocumentRepository;
import bg.assetmanager.repository.server.PhysicalServerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DocumentStorageService {

    private final ServerDocumentRepository docRepository;
    private final PhysicalServerRepository serverRepository;

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    @Transactional
    public ServerDocument store(UUID serverId, MultipartFile file, User uploader) {
        PhysicalServer server = serverRepository.findById(serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Server not found"));

        String originalName = file.getOriginalFilename() != null
            ? file.getOriginalFilename() : "document";
        String ext = originalName.contains(".")
            ? originalName.substring(originalName.lastIndexOf('.')) : "";
        String storedName = UUID.randomUUID() + ext;

        try {
            Path dir = Paths.get(uploadDir, "servers", serverId.toString());
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(storedName));
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "Failed to store file: " + e.getMessage());
        }

        ServerDocument doc = ServerDocument.builder()
            .server(server)
            .originalName(originalName)
            .storedName(storedName)
            .mimeType(file.getContentType())
            .sizeBytes(file.getSize())
            .uploadedBy(uploader)
            .build();

        return docRepository.save(doc);
    }

    public Path resolveFile(UUID serverId, Long docId) {
        ServerDocument doc = docRepository.findByIdAndServerId(docId, serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));
        return Paths.get(uploadDir, "servers", serverId.toString(), doc.getStoredName());
    }

    public List<ServerDocument> listForServer(UUID serverId) {
        return docRepository.findByServerIdOrderByUploadedAtDesc(serverId);
    }

    @Transactional
    public void delete(UUID serverId, Long docId) {
        ServerDocument doc = docRepository.findByIdAndServerId(docId, serverId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document not found"));

        Path file = Paths.get(uploadDir, "servers", serverId.toString(), doc.getStoredName());
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {}

        docRepository.delete(doc);
    }
}
