package com.tomato.service;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Map;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

import com.tomato.config.AppProperties;
import com.tomato.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Validates, resizes (max 512x512, preserving aspect ratio), strips metadata,
 * and compresses profile images for persistent MongoDB GridFS storage.
 */
@Component
public class AvatarImageProcessor
{
    private static final long MAX_PIXEL_COUNT = 25_000_000L;

    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private final AppProperties appProperties;

    public AvatarImageProcessor(AppProperties appProperties)
    {
        this.appProperties = appProperties;
    }

    public CompressedAvatar validateAndCompress(byte[] rawBytes, String declaredContentType)
    {
        if (rawBytes == null || rawBytes.length == 0)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please select an image file to upload");
        }

        long maxBytes = appProperties.getAvatar().getMaxBytes();
        if (rawBytes.length > maxBytes)
        {
            long maxMb = Math.max(1, maxBytes / (1024L * 1024L));
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Profile picture must be smaller than " + maxMb + " MB");
        }

        String normalizedType = declaredContentType != null
                ? declaredContentType.trim().toLowerCase()
                : "";
        String extension = ALLOWED_CONTENT_TYPES.get(normalizedType);
        if (extension == null)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Unsupported image format. Allowed formats: JPEG, PNG, WebP");
        }

        if (!hasValidImageSignature(rawBytes, extension))
        {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Uploaded file content does not match a valid JPEG, PNG, or WebP image");
        }

        BufferedImage source = decodeSafely(rawBytes);
        int maxDim = Math.max(64, appProperties.getAvatar().getMaxDimension());
        int[] target = computeTargetDimensions(source.getWidth(), source.getHeight(), maxDim);
        boolean keepTransparency = hasVisibleTransparency(source);

        // Rendering into a fresh BufferedImage automatically strips EXIF, GPS, and comment metadata.
        BufferedImage resized = renderCleanImage(source, target[0], target[1], keepTransparency);
        byte[] compressed;
        String outputContentType;
        String outputExtension;

        if (keepTransparency)
        {
            compressed = encodePng(resized);
            outputContentType = "image/png";
            outputExtension = "png";
        }
        else
        {
            float quality = clampQuality(appProperties.getAvatar().getJpegQuality());
            compressed = encodeJpeg(resized, quality);
            outputContentType = "image/jpeg";
            outputExtension = "jpg";
        }

        return new CompressedAvatar(
                compressed,
                outputContentType,
                outputExtension,
                target[0],
                target[1],
                rawBytes.length,
                compressed.length
        );
    }

    public boolean hasValidImageSignature(byte[] bytes, String extension)
    {
        if (bytes == null || bytes.length < 12)
        {
            return false;
        }
        return switch (extension)
        {
            case "jpg" -> (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "png" -> (bytes[0] & 0xFF) == 0x89
                    && (bytes[1] & 0xFF) == 0x50
                    && (bytes[2] & 0xFF) == 0x4E
                    && (bytes[3] & 0xFF) == 0x47
                    && (bytes[4] & 0xFF) == 0x0D
                    && (bytes[5] & 0xFF) == 0x0A
                    && (bytes[6] & 0xFF) == 0x1A
                    && (bytes[7] & 0xFF) == 0x0A;
            case "webp" -> bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    private BufferedImage decodeSafely(byte[] rawBytes)
    {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(rawBytes)))
        {
            if (iis == null)
            {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid or corrupted image file");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext())
            {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Unsupported or corrupted image format. Please upload a valid JPEG, PNG, or WebP image");
            }
            ImageReader reader = readers.next();
            try
            {
                reader.setInput(iis, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * (long) height > MAX_PIXEL_COUNT)
                {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Image dimensions are invalid or too large");
                }
                BufferedImage decoded = reader.read(0);
                if (decoded == null)
                {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Could not decode uploaded image");
                }
                return decoded;
            }
            finally
            {
                reader.dispose();
            }
        }
        catch (ApiException ex)
        {
            throw ex;
        }
        catch (Exception ex)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Corrupted or unreadable image file");
        }
    }

    private int[] computeTargetDimensions(int width, int height, int maxDimension)
    {
        if (width <= maxDimension && height <= maxDimension)
        {
            return new int[] {width, height};
        }
        double scale = Math.min((double) maxDimension / width, (double) maxDimension / height);
        int targetW = Math.max(1, (int) Math.round(width * scale));
        int targetH = Math.max(1, (int) Math.round(height * scale));
        return new int[] {targetW, targetH};
    }

    private boolean hasVisibleTransparency(BufferedImage img)
    {
        if (!img.getColorModel().hasAlpha())
        {
            return false;
        }
        int stepX = Math.max(1, img.getWidth() / 64);
        int stepY = Math.max(1, img.getHeight() / 64);
        for (int y = 0; y < img.getHeight(); y += stepY)
        {
            for (int x = 0; x < img.getWidth(); x += stepX)
            {
                int alpha = (img.getRGB(x, y) >>> 24) & 0xFF;
                if (alpha < 250)
                {
                    return true;
                }
            }
        }
        return false;
    }

    private BufferedImage renderCleanImage(BufferedImage source, int targetW, int targetH, boolean keepAlpha)
    {
        int type = keepAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage output = new BufferedImage(targetW, targetH, type);
        Graphics2D g2d = output.createGraphics();
        try
        {
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (!keepAlpha)
            {
                g2d.setColor(Color.WHITE);
                g2d.fillRect(0, 0, targetW, targetH);
            }
            g2d.drawImage(source, 0, 0, targetW, targetH, null);
        }
        finally
        {
            g2d.dispose();
        }
        return output;
    }

    private byte[] encodeJpeg(BufferedImage image, float quality)
    {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext())
        {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "JPEG encoder unavailable");
        }
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(baos))
        {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed())
            {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(quality);
            }
            writer.write(null, new IIOImage(image, null, null), param);
            ios.flush();
            return baos.toByteArray();
        }
        catch (IOException ex)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Failed to compress JPEG image");
        }
        finally
        {
            writer.dispose();
        }
    }

    private byte[] encodePng(BufferedImage image)
    {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream())
        {
            if (!ImageIO.write(image, "png", baos))
            {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "PNG encoder unavailable");
            }
            return baos.toByteArray();
        }
        catch (IOException ex)
        {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Failed to compress PNG image");
        }
    }

    private float clampQuality(float q)
    {
        if (q < 0.3f)
        {
            return 0.3f;
        }
        if (q > 0.95f)
        {
            return 0.95f;
        }
        return q;
    }

    public record CompressedAvatar(
            byte[] bytes,
            String contentType,
            String extension,
            int width,
            int height,
            int originalBytes,
            int compressedBytes
    )
    {
    }
}
