package com.example.smartmall.file.domain;

import java.time.LocalDateTime;
import java.util.List;

public interface KnowledgeUploadCleanupRepository {
    FileRow findOwned(long fileId,long owner,String bucket,boolean lock);
    List<FileRow> listOwned(long owner,String bucket,Long cursor,int limit);
    Task findTask(long fileId,boolean lock);
    void insert(long id,long fileId,long owner,String fingerprint,LocalDateTime now);
    void save(long id,String status,int attempts,String token,LocalDateTime leaseUntil,String outcome,String error,LocalDateTime finished,LocalDateTime now);
    boolean failUploading(long fileId);
    boolean markDeleted(long fileId,LocalDateTime now);
    void audit(String action,long taskId,long fileId,long actor,String role,String trace,String status,int attempts,String outcome,String error);
    boolean hasCompletionReceipt(long taskId,long fileId);
    record FileRow(long id,long owner,String bucket,String key,String filename,String contentType,long sizeBytes,byte[] sha256,
                   String status,LocalDateTime createdAt,LocalDateTime deletedAt) {
        public FileRow{sha256=sha256.clone();}
        @Override public byte[] sha256(){return sha256.clone();}
    }
    record Task(long id,long fileId,long owner,String fingerprint,String status,int attempts,String token,LocalDateTime leaseUntil,
                String outcome,String error,LocalDateTime createdAt,LocalDateTime updatedAt,LocalDateTime finishedAt) {}
}
