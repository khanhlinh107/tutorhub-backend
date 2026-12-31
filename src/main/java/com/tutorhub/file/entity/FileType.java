package com.tutorhub.file.entity;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

/** The files people may upload, recognised by their content because names and browsers can be wrong. */
public enum FileType {

    PDF("application/pdf", c -> has(c, 0, ascii("%PDF-")), "pdf"),
    JPEG("image/jpeg", c -> has(c, 0, hex("FFD8FF")), "jpg", "jpeg"),
    PNG("image/png", c -> has(c, 0, hex("89504E470D0A1A0A")), "png"),
    WEBP("image/webp", c -> has(c, 0, ascii("RIFF")) && has(c, 8, ascii("WEBP")), "webp"),
    /** Excel and PowerPoint files start with the same bytes, so the name of the main part decides. */
    DOC("application/msword", c -> has(c, 0, hex("D0CF11E0A1B11AE1"))
            && contains(c, "WordDocument".getBytes(StandardCharsets.UTF_16LE)), "doc"),
    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            c -> has(c, 0, hex("504B0304")) && contains(c, ascii("word/document")), "docx");

    private final String contentType;
    private final Predicate<byte[]> signature;
    private final List<String> extensions;

    FileType(String contentType, Predicate<byte[]> signature, String... extensions) {
        this.contentType = contentType;
        this.signature = signature;
        this.extensions = List.of(extensions);
    }

    public static Optional<FileType> of(byte[] content) {
        return Arrays.stream(values()).filter(type -> type.signature.test(content)).findFirst();
    }

    /** Computers open a file by its extension, so the name always ends with one that fits the content. */
    public String named(String name) {
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return name.contains(".") && extensions.contains(extension) ? name : name + "." + extensions.getFirst();
    }

    public String getContentType() {
        return contentType;
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] hex(String bytes) {
        return HexFormat.of().parseHex(bytes);
    }

    private static boolean has(byte[] content, int offset, byte[] part) {
        return content.length >= offset + part.length
                && Arrays.equals(content, offset, offset + part.length, part, 0, part.length);
    }

    private static boolean contains(byte[] content, byte[] part) {
        for (int i = 0; i <= content.length - part.length; i++) {
            if (has(content, i, part)) {
                return true;
            }
        }
        return false;
    }
}
