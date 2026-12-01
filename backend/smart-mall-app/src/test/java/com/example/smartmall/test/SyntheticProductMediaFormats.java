// 声明 com.example.smartmall.test 包，归属测试辅助对象。
package com.example.smartmall.test;

// 引入 ByteArrayInputStream，用于输入输出及异常处理。
import java.io.ByteArrayInputStream;
// 引入 ByteArrayOutputStream，用于输入输出及异常处理。
import java.io.ByteArrayOutputStream;
// 引入 Base64，用于集合、空值包装或通用工具。
import java.util.Base64;
// 引入 PDDocument，用于当前实现所需的第三方类型。
import org.apache.pdfbox.pdmodel.PDDocument;
// 引入 PDPage，用于当前实现所需的第三方类型。
import org.apache.pdfbox.pdmodel.PDPage;

/** Owned synthetic fixtures; WebP/MP4 encoded and independently decoded locally, no runtime CLI required. */
// 生成小型合成图片、PDF、WebP 和 MP4 字节，用于文件类型识别测试。
public final class SyntheticProductMediaFormats {
    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private SyntheticProductMediaFormats() {}

    // 在内存生成 16×16 的 JPEG 测试图片。
    public static byte[] jpeg() throws Exception {
        // 创建image（var），初始化参数见当前表达式。
        var image=new java.awt.image.BufferedImage(16,16,java.awt.image.BufferedImage.TYPE_INT_RGB);
        // 在 `y < 16` 成立期间重复处理当前逻辑。
        for(int y=0;y<16;y++)for(int x=0;x<16;x++)image.setRGB(x,y,0x336699);
        // 创建输出缓冲区（var），初始化参数见当前表达式。
        var out=new ByteArrayOutputStream();
        // 检查 `!javax.imageio.ImageIO.write(image, "jpeg", out)`；条件满足时拒绝当前输入或状态。
        if(!javax.imageio.ImageIO.write(image,"jpeg",out))throw new IllegalStateException("JPEG encoder missing");
        // 计算字节内容（byte[]）：`out.toByteArray()`。
        byte[] bytes=out.toByteArray();
        // 创建decoded（var），初始化参数见当前表达式。
        var decoded=javax.imageio.ImageIO.read(new ByteArrayInputStream(bytes));
        // 检查 `decoded.getWidth() != 16 || decoded.getHeight() != 16`；条件满足时拒绝当前输入或状态。
        if(decoded.getWidth()!=16||decoded.getHeight()!=16)throw new IllegalStateException("Bad JPEG fixture");
        // 返回 字节内容，作为当前方法的处理结果。
        return bytes;
    }
    // 在内存创建一个 PDF 测试文档并返回其字节内容。
    public static byte[] pdf() throws Exception {
        // 创建输出缓冲区（var），初始化参数见当前表达式。
        var out=new ByteArrayOutputStream();
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try(var document=new PDDocument()){document.addPage(new PDPage());document.save(out);}
        // 计算字节内容（byte[]）：`out.toByteArray()`。
        byte[] bytes=out.toByteArray();
        // 在异常边界内执行下方操作；try 括号中声明的资源会在退出时自动关闭。
        try(var document=org.apache.pdfbox.Loader.loadPDF(bytes)){
            // 检查 `document.getNumberOfPages() != 1`；条件满足时拒绝当前输入或状态。
            if(document.getNumberOfPages()!=1)throw new IllegalStateException("Bad PDF fixture");
        }
        // 返回 字节内容，作为当前方法的处理结果。
        return bytes;
    }
    // 解码内置合成 WebP 样例，供媒体识别测试使用。
    public static byte[] webp() {
        // 返回 `Base64.getDecoder().decode("UklGRhwAAABXRUJQVlA4TA8AAAAvD8ADAAcQ0f/+ByKi/wEA")`，作为当前方法的处理结果。
        return Base64.getDecoder().decode(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "UklGRhwAAABXRUJQVlA4TA8AAAAvD8ADAAcQ0f/+ByKi/wEA");
    }
    // 解码内置合成 MP4 样例，供媒体识别测试使用。
    public static byte[] mp4() {
        // 返回条件判断结果：`Base64.getDecoder().decode("AAAAJGZ0eXBpc29tAAACAGlzb21pc282aXNvMmF2YzFtcDQxAAAC7W1vb3YAAABsbXZoZAAAAAAAAAAAA…`。
        return Base64.getDecoder().decode(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "AAAAJGZ0eXBpc29tAAACAGlzb21pc282aXNvMmF2YzFtcDQxAAAC7W1vb3YAAABsbXZoZAAAAAAAAAAAAAAAAAAAA+gAAAAAAAEA"
                // 继续拼接当前表达式所需的文本或数值：+ "AAEAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA…。
                + "AAEAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
                // 继续拼接当前表达式所需的文本或数值：+ "AAIAAAHvdHJhawAAAFx0a2hkAAAAAwAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAA…。
                + "AAIAAAHvdHJhawAAAFx0a2hkAAAAAwAAAAAAAAAAAAAAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAABAAAAAAAAAAAAAAAAAAAA"
                // 继续拼接当前表达式所需的文本或数值：+ "AQAAAAAAAAAAAAAAAAAAQAAAAAAQAAAAEAAAAAABi21kaWEAAAAgbWRoZAAAAAAAAAAAAAAAAAAAQAAAAAAAVcQAAAAAAC1o…。
                + "AQAAAAAAAAAAAAAAAAAAQAAAAAAQAAAAEAAAAAABi21kaWEAAAAgbWRoZAAAAAAAAAAAAAAAAAAAQAAAAAAAVcQAAAAAAC1oZGxy"
                // 继续拼接当前表达式所需的文本或数值：+ "AAAAAAAAAAB2aWRlAAAAAAAAAAAAAAAAVmlkZW9IYW5kbGVyAAAAATZtaW5mAAAAFHZtaGQAAAABAAAAAAAAAAAAAAAkZGlu…。
                + "AAAAAAAAAAB2aWRlAAAAAAAAAAAAAAAAVmlkZW9IYW5kbGVyAAAAATZtaW5mAAAAFHZtaGQAAAABAAAAAAAAAAAAAAAkZGluZgAA"
                // 继续拼接当前表达式所需的文本或数值：+ "ABxkcmVmAAAAAAAAAAEAAAAMdXJsIAAAAAEAAAD2c3RibAAAAKpzdHNkAAAAAAAAAAEAAACaYXZjMQAAAAAAAAABAAAAAAAA…。
                + "ABxkcmVmAAAAAAAAAAEAAAAMdXJsIAAAAAEAAAD2c3RibAAAAKpzdHNkAAAAAAAAAAEAAACaYXZjMQAAAAAAAAABAAAAAAAAAAAA"
                // 继续拼接当前表达式所需的文本或数值：+ "AAAAAAAAAAAQABAASAAAAEgAAAAAAAAAARVMYXZjNjIuMjguMTAyIGxpYngyNjQAAAAAAAAAAAAAABj//wAAADRhdmNDAWQA…。
                + "AAAAAAAAAAAQABAASAAAAEgAAAAAAAAAARVMYXZjNjIuMjguMTAyIGxpYngyNjQAAAAAAAAAAAAAABj//wAAADRhdmNDAWQACv/h"
                // 继续拼接当前表达式所需的文本或数值：+ "ABdnZAAKrNlewEQAAAMABAAAAwAIPEiWWAEABmjr48siwP34+AAAAAAQcGFzcAAAAAEAAAABAAAAEHN0dHMAAAAAAAAAAAAA…。
                + "ABdnZAAKrNlewEQAAAMABAAAAwAIPEiWWAEABmjr48siwP34+AAAAAAQcGFzcAAAAAEAAAABAAAAEHN0dHMAAAAAAAAAAAAAABBz"
                // 继续拼接当前表达式所需的文本或数值：+ "dHNjAAAAAAAAAAAAAAAUc3RzegAAAAAAAAAAAAAAAAAAABBzdGNvAAAAAAAAAAAAAAAobXZleAAAACB0cmV4AAAAAAAAAAEA…。
                + "dHNjAAAAAAAAAAAAAAAUc3RzegAAAAAAAAAAAAAAAAAAABBzdGNvAAAAAAAAAAAAAAAobXZleAAAACB0cmV4AAAAAAAAAAEAAAAB"
                // 继续拼接当前表达式所需的文本或数值：+ "AAAAAAAAAAAAAAAAAAAAYnVkdGEAAABabWV0YQAAAAAAAAAhaGRscgAAAAAAAAAAbWRpcmFwcGwAAAAAAAAAAAAAAAAtaWxz…。
                + "AAAAAAAAAAAAAAAAAAAAYnVkdGEAAABabWV0YQAAAAAAAAAhaGRscgAAAAAAAAAAbWRpcmFwcGwAAAAAAAAAAAAAAAAtaWxzdAAA"
                // 继续拼接当前表达式所需的文本或数值：+ "ACWpdG9vAAAAHWRhdGEAAAABAAAAAExhdmY2Mi4xMi4xMDIAAABwbW9vZgAAABBtZmhkAAAAAAAAAAEAAABYdHJhZgAAACR0…。
                + "ACWpdG9vAAAAHWRhdGEAAAABAAAAAExhdmY2Mi4xMi4xMDIAAABwbW9vZgAAABBtZmhkAAAAAAAAAAEAAABYdHJhZgAAACR0Zmhk"
                // 继续拼接当前表达式所需的文本或数值：+ "AAAAOQAAAAEAAAAAAAADEQAAQAAAAALLAQEAAAAAABR0ZmR0AQAAAAAAAAAAAAAAAAAAGHRydW4AAAAFAAAAAQAAAHgCAAAA…。
                + "AAAAOQAAAAEAAAAAAAADEQAAQAAAAALLAQEAAAAAABR0ZmR0AQAAAAAAAAAAAAAAAAAAGHRydW4AAAAFAAAAAQAAAHgCAAAAAAAC"
                // 继续拼接当前表达式所需的文本或数值：+ "021kYXQAAAKtBgX//6ncRem95tlIt5Ys2CDZI+7veDI2NCAtIGNvcmUgMTY1IHIzMjIyIGIzNTYwNWEgLSBILjI2NC9NUEVH…。
                + "021kYXQAAAKtBgX//6ncRem95tlIt5Ys2CDZI+7veDI2NCAtIGNvcmUgMTY1IHIzMjIyIGIzNTYwNWEgLSBILjI2NC9NUEVHLTQg"
                // 继续拼接当前表达式所需的文本或数值：+ "QVZDIGNvZGVjIC0gQ29weWxlZnQgMjAwMy0yMDI1IC0gaHR0cDovL3d3dy52aWRlb2xhbi5vcmcveDI2NC5odG1sIC0gb3B0…。
                + "QVZDIGNvZGVjIC0gQ29weWxlZnQgMjAwMy0yMDI1IC0gaHR0cDovL3d3dy52aWRlb2xhbi5vcmcveDI2NC5odG1sIC0gb3B0aW9u"
                // 继续拼接当前表达式所需的文本或数值：+ "czogY2FiYWM9MSByZWY9MyBkZWJsb2NrPTE6MDowIGFuYWx5c2U9MHgzOjB4MTEzIG1lPWhleCBzdWJtZT03IHBzeT0xIHBz…。
                + "czogY2FiYWM9MSByZWY9MyBkZWJsb2NrPTE6MDowIGFuYWx5c2U9MHgzOjB4MTEzIG1lPWhleCBzdWJtZT03IHBzeT0xIHBzeV9y"
                // 继续拼接当前表达式所需的文本或数值：+ "ZD0xLjAwOjAuMDAgbWl4ZWRfcmVmPTEgbWVfcmFuZ2U9MTYgY2hyb21hX21lPTEgdHJlbGxpcz0xIDh4OGRjdD0xIGNxbT0w…。
                + "ZD0xLjAwOjAuMDAgbWl4ZWRfcmVmPTEgbWVfcmFuZ2U9MTYgY2hyb21hX21lPTEgdHJlbGxpcz0xIDh4OGRjdD0xIGNxbT0wIGRl"
                // 继续拼接当前表达式所需的文本或数值：+ "YWR6b25lPTIxLDExIGZhc3RfcHNraXA9MSBjaHJvbWFfcXBfb2Zmc2V0PS0yIHRocmVhZHM9MSBsb29rYWhlYWRfdGhyZWFk…。
                + "YWR6b25lPTIxLDExIGZhc3RfcHNraXA9MSBjaHJvbWFfcXBfb2Zmc2V0PS0yIHRocmVhZHM9MSBsb29rYWhlYWRfdGhyZWFkcz0x"
                // 继续拼接当前表达式所需的文本或数值：+ "IHNsaWNlZF90aHJlYWRzPTAgbnI9MCBkZWNpbWF0ZT0xIGludGVybGFjZWQ9MCBibHVyYXlfY29tcGF0PTAgY29uc3RyYWlu…。
                + "IHNsaWNlZF90aHJlYWRzPTAgbnI9MCBkZWNpbWF0ZT0xIGludGVybGFjZWQ9MCBibHVyYXlfY29tcGF0PTAgY29uc3RyYWluZWRf"
                // 继续拼接当前表达式所需的文本或数值：+ "aW50cmE9MCBiZnJhbWVzPTMgYl9weXJhbWlkPTIgYl9hZGFwdD0xIGJfYmlhcz0wIGRpcmVjdD0xIHdlaWdodGI9MSBvcGVu…。
                + "aW50cmE9MCBiZnJhbWVzPTMgYl9weXJhbWlkPTIgYl9hZGFwdD0xIGJfYmlhcz0wIGRpcmVjdD0xIHdlaWdodGI9MSBvcGVuX2dv"
                // 继续拼接当前表达式所需的文本或数值：+ "cD0wIHdlaWdodHA9MiBrZXlpbnQ9MjUwIGtleWludF9taW49MSBzY2VuZWN1dD00MCBpbnRyYV9yZWZyZXNoPTAgcmNfbG9v…。
                + "cD0wIHdlaWdodHA9MiBrZXlpbnQ9MjUwIGtleWludF9taW49MSBzY2VuZWN1dD00MCBpbnRyYV9yZWZyZXNoPTAgcmNfbG9va2Fo"
                // 继续拼接当前表达式所需的文本或数值：+ "ZWFkPTQwIHJjPWNyZiBtYnRyZWU9MSBjcmY9MjMuMCBxY29tcD0wLjYwIHFwbWluPTAgcXBtYXg9NjkgcXBzdGVwPTQgaXBf…。
                + "ZWFkPTQwIHJjPWNyZiBtYnRyZWU9MSBjcmY9MjMuMCBxY29tcD0wLjYwIHFwbWluPTAgcXBtYXg9NjkgcXBzdGVwPTQgaXBfcmF0"
                // 继续拼接当前表达式所需的文本或数值：+ "aW89MS40MCBhcT0xOjEuMDAAgAAAABZliIQAFf/+7M9+BTcgPIv1lAh0tW+BAAAAQ21mcmEAAAArdGZyYQEAAAAAAAABAAAA…。
                + "aW89MS40MCBhcT0xOjEuMDAAgAAAABZliIQAFf/+7M9+BTcgPIv1lAh0tW+BAAAAQ21mcmEAAAArdGZyYQEAAAAAAAABAAAAAAAA"
                // 继续拼接当前表达式所需的文本或数值：+ "AAEAAAAAAAAAAAAAAAAAAAMRAQEBAAAAEG1mcm8AAAAAAAAAQw==");。
                + "AAEAAAAAAAAAAAAAAAAAAAMRAQEBAAAAEG1mcm8AAAAAAAAAQw==");
    }
}
