package com.tutorhub.file.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** One file per key in a directory outside the website. Back it up together with the database. */
@Component
@ConditionalOnProperty(name = "app.files.store", havingValue = "disk")
class DiskFileStorage implements FileStorage {

    private static final Logger log = LoggerFactory.getLogger(DiskFileStorage.class);

    private final Path directory;

    DiskFileStorage(@Value("${app.files.dir}") Path directory) throws IOException {
        this.directory = Files.createDirectories(directory.toAbsolutePath());
        log.info("Uploaded files are kept in {}", this.directory);
    }

    @Override
    public void write(String key, byte[] content) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    remove(key);
                }
            }
        });
        try {
            Files.write(directory.resolve(key), content, StandardOpenOption.CREATE_NEW);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public byte[] read(String key) {
        try {
            return Files.readAllBytes(directory.resolve(key));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public void delete(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                remove(key);
            }
        });
    }

    /** Runs after the transaction, when its result can no longer change: a leftover file only takes space. */
    private void remove(String key) {
        try {
            Files.deleteIfExists(directory.resolve(key));
        } catch (IOException ex) {
            log.warn("Could not delete the file {}", key, ex);
        }
    }
}
