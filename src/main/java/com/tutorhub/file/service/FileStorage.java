package com.tutorhub.file.service;

/**
 * Keeps the content of files under random keys. Call it inside a transaction: nothing stays when the transaction is
 * rolled back, and nothing is lost before it is committed.
 */
interface FileStorage {

    void write(String key, byte[] content);

    byte[] read(String key);

    void delete(String key);
}
