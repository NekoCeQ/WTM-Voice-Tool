package com.wtmt.voicechanger.shizuku;

import android.os.ParcelFileDescriptor;

interface IFileService {
    void destroy() = 16777114;

    boolean exists(String path) = 1;
    boolean isDirectory(String path) = 2;
    boolean mkdirs(String path) = 3;
    String listFilesJson(String dirPath, boolean recursive) = 4;
    boolean copyFromFd(in ParcelFileDescriptor srcFd, String destPath) = 5;
    boolean copyToFd(String srcPath, in ParcelFileDescriptor destFd) = 6;
    boolean deletePath(String path) = 7;
    String sha256(String path) = 8;
    long fileSize(String path) = 9;
    boolean isProcessRunning(String packageName) = 10;
    void setAllowedPackage(String packageName) = 11;
}
