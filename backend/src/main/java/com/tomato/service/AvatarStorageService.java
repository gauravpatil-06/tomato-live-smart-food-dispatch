package com.tomato.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

import com.mongodb.client.gridfs.model.GridFSFile;
import com.tomato.exception.ApiException;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Persistent profile avatar storage backed by MongoDB Atlas GridFS.
 * Never writes images to local disk and never stores Base64 strings in user documents.
 */
@Service
public class AvatarStorageService
{
    private static final Logger log = LoggerFactory.getLogger(AvatarStorageService.class);

    private final GridFsTemplate gridFsTemplate;

    public AvatarStorageService(GridFsTemplate avatarGridFsTemplate)
    {
        this.gridFsTemplate = avatarGridFsTemplate;
    }

    public String storeAvatar(Long userId,
                              AvatarImageProcessor.CompressedAvatar image,
                              String originalFilename,
                              Instant uploadedAt)
    {
        String sanitizedOriginal = sanitizeFilename(originalFilename);
        String storageName = "avatar_user_" + userId + "_" + UUID.randomUUID().toString().substring(0, 8)
                + "." + image.extension();

        Document metadata = new Document()
                .append("userId", userId)
                .append("contentType", image.contentType())
                .append("originalFilename", sanitizedOriginal)
                .append("uploadedAt", uploadedAt.toString())
                .append("width", image.width())
                .append("height", image.height())
                .append("originalBytes", image.originalBytes())
                .append("compressedBytes", image.compressedBytes());

        ObjectId fileId = gridFsTemplate.store(
                new ByteArrayInputStream(image.bytes()),
                storageName,
                image.contentType(),
                metadata
        );
        return fileId.toHexString();
    }

    public LoadedAvatar loadAvatar(String gridFsId)
    {
        if (gridFsId == null || !ObjectId.isValid(gridFsId))
        {
            return null;
        }
        GridFSFile gridFile = gridFsTemplate.findOne(
                Query.query(Criteria.where("_id").is(new ObjectId(gridFsId)))
        );
        if (gridFile == null)
        {
            return null;
        }
        GridFsResource resource = gridFsTemplate.getResource(gridFile);
        try
        {
            byte[] bytes = resource.getInputStream().readAllBytes();
            Document meta = gridFile.getMetadata();
            String contentType = (meta != null && meta.getString("contentType") != null)
                    ? meta.getString("contentType")
                    : "image/jpeg";
            Instant uploadedAt = gridFile.getUploadDate() != null
                    ? gridFile.getUploadDate().toInstant()
                    : Instant.now();
            return new LoadedAvatar(bytes, contentType, uploadedAt);
        }
        catch (IOException ex)
        {
            log.warn("Failed reading GridFS avatar {}: {}", gridFsId, ex.getMessage());
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read profile picture");
        }
    }

    public void deleteAvatarQuietly(String gridFsId)
    {
        if (gridFsId == null || !ObjectId.isValid(gridFsId))
        {
            return;
        }
        try
        {
            gridFsTemplate.delete(Query.query(Criteria.where("_id").is(new ObjectId(gridFsId))));
        }
        catch (Exception ex)
        {
            log.warn("GridFS avatar cleanup failed for {}: {}", gridFsId, ex.getClass().getSimpleName());
        }
    }

    private String sanitizeFilename(String originalFilename)
    {
        if (originalFilename == null || originalFilename.isBlank())
        {
            return "avatar";
        }
        String base = originalFilename.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        if (slash >= 0)
        {
            base = base.substring(slash + 1);
        }
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        if (cleaned.length() > 100)
        {
            cleaned = cleaned.substring(cleaned.length() - 100);
        }
        return cleaned.isBlank() ? "avatar" : cleaned;
    }

    public record LoadedAvatar(byte[] bytes, String contentType, Instant uploadedAt)
    {
    }
}
