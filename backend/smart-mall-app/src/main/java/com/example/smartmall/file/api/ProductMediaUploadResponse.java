// 文件管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.file.api;

// 引入 UploadedProductMedia：UploadedProductMedia 提供的类型或方法支持。
import com.example.smartmall.file.application.ProductMediaUploadService.UploadedProductMedia;

// 对外响应结构：ProductMediaUpload；标识以接口约定格式输出。
public record ProductMediaUploadResponse(
        // 声明或接收 fileId：文件标识。
        String fileId,
        // 声明或接收 originalName：原始文件名。
        String originalName,
        // 声明或接收 contentType：文件 MIME 类型。
        String contentType,
        // 声明或接收 sizeBytes：文件字节数。
        long sizeBytes,
        // 声明或接收 sha256：文件内容 SHA-256 摘要。
        String sha256,
        // 声明或接收 status：业务状态。
        String status) {

    // 将领域结果转换为对外响应，按接口约定处理标识和诊断。
    public static ProductMediaUploadResponse from(UploadedProductMedia media) {
        // 返回ProductMediaUploadResponse 数据。
        return new ProductMediaUploadResponse(
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将领域结果转换为对外响应，按接口约定处理标识和诊断。
                Long.toUnsignedString(media.fileId()),
                // 传入media的原始文件名，供当前对象映射或边界校验使用。
                media.originalName(),
                // 传入media的文件 MIME 类型，供当前对象映射或边界校验使用。
                media.contentType(),
                // 传入media的文件字节数，供当前对象映射或边界校验使用。
                media.sizeBytes(),
                // 传入media的文件内容 SHA-256 摘要，供当前对象映射或边界校验使用。
                media.sha256(),
                // 传入media的业务状态，供当前对象映射或边界校验使用。
                media.status());
    }
}
