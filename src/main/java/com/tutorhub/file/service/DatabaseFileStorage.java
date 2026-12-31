package com.tutorhub.file.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** For hosts that throw away the disk on every start, such as the free plan of Render. */
@Component
@ConditionalOnProperty(name = "app.files.store", havingValue = "database")
class DatabaseFileStorage implements FileStorage {

    private final JdbcTemplate jdbc;

    DatabaseFileStorage(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void write(String key, byte[] content) {
        jdbc.update("INSERT INTO file_contents (storage_key, content) VALUES (?, ?)", key, content);
    }

    @Override
    public byte[] read(String key) {
        return jdbc.queryForObject("SELECT content FROM file_contents WHERE storage_key = ?", byte[].class, key);
    }

    @Override
    public void delete(String key) {
        jdbc.update("DELETE FROM file_contents WHERE storage_key = ?", key);
    }
}
