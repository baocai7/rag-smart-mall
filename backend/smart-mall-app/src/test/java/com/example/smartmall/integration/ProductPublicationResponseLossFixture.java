// 将当前测试归入集成测试包，便于复用同包场景与测试夹具。
package com.example.smartmall.integration;

// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.elasticsearch.ElasticsearchClient;
// 引入 JSON 编解码类型，构造请求并读取接口或模型返回内容。
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import co.elastic.clients.transport.rest_client.RestClientTransport;
// 引入本地 HTTP 服务，模拟可控模型响应或远程响应丢失。
import com.sun.net.httpserver.HttpServer;
// 引入 Java 标准库类型，支持本场景的基础数据与资源操作。
import java.net.*;
// 引入 Java 真实 HTTP 请求、响应与客户端工具。
import java.net.http.*;
// 引入 Java 固定时刻、有效期和超时计算工具。
import java.time.Duration;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.*;
// 引入 Java 并发任务、超时与交错同步工具。
import java.util.concurrent.atomic.AtomicInteger;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import org.apache.http.HttpHost;
// 引入 Elasticsearch 客户端与传输类型，操作真实测试索引及别名。
import org.elasticsearch.client.RestClient;

// 代理真实 ES 操作，在别名更新已应用后丢弃响应，模拟发布结果未知。
/** Forwards actual ES operations; deliberately drops alias-update responses after ES applies them. */
// 验证商品索引发布与别名切换恢复的集成行为。
final class ProductPublicationResponseLossFixture implements AutoCloseable {
    // 创建线程安全调用计数器。
    final AtomicInteger aliasUpdates=new AtomicInteger();
    // 创建场景所需线程池，支持受控并发或心跳调度。
    final ExecutorService threads=Executors.newCachedThreadPool();
    // 创建具有连接超时的真实 HTTP 客户端，防止测试无限等待。
    final HttpClient upstream=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    // 保存 本地合成 HTTP 服务，供本类场景共享。
    final HttpServer server;
    // 保存 Elasticsearch HTTP 传输层，供本类场景共享。
    final RestClientTransport transport;
    // 保存 实际 HTTP 客户端，供本类场景共享。
    final ElasticsearchClient client;
    // 启动本地 HTTP 故障代理，在实际远程操作成功后丢弃响应，模拟结果未知窗口。
    ProductPublicationResponseLossFixture()throws Exception{
        // 保存 测试浏览器请求来源，供后续测试步骤使用。
        String origin="http://"+ProductPublicationIT.ES.getHost()+":"+ProductPublicationIT.ES.getMappedPort(9200);
        // 选择本机回环地址与随机可用端口，隔离合成模型服务。
        // 给本地服务配置测试线程池。
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(threads);
        // 注册本地合成上游的 HTTP 路由与响应处理。
        server.createContext("/",exchange->{try(exchange){
            // 读取并消费模型请求体，再按当前测试模式产生受控响应。
            byte[] body=exchange.getRequestBody().readAllBytes();
            // 以当前随机端口资源路径构造 HTTP 请求，并设置有限超时。
            var request=HttpRequest.newBuilder(URI.create(origin+exchange.getRequestURI())).timeout(Duration.ofSeconds(5))
                    // 声明请求体为 JSON 或 multipart，走实际 HTTP 解析流程。
                    .header("Content-Type","application/json").method(exchange.getRequestMethod(),HttpRequest.BodyPublishers.ofByteArray(body)).build();
            // 保存 HTTP 响应，供后续测试步骤使用。
            HttpResponse<byte[]> response;
            // 进入需要故障恢复或异常断言保护的测试步骤。
            // 发送测试 HTTP 请求或本地桩响应，保持调用结果可验证。
            // 捕获并发等待中断，按测试约定恢复中断标记并退出等待。
            // 将当前异常向外传播，使依赖故障或同步失败不能被误判为正常结果。
            try{response=upstream.send(request,HttpResponse.BodyHandlers.ofByteArray());}catch(InterruptedException e){Thread.currentThread().interrupt();throw new java.io.IOException("Synthetic proxy interrupted");}
            // 按 (exchange.getRequestURI() 条件决定是否处理当前请求或退出等待。
            // 已达到当前等待或响应分支的目标，结束本次方法处理。
            if(exchange.getRequestURI().getPath().equals("/_aliases")&&exchange.getRequestMethod().equals("POST")){aliasUpdates.incrementAndGet();return;}
            // 设置本地桩的响应内容类型，让客户端按 JSON 错误或 SSE 流解析。
            for(String name:java.util.List.of("Content-Type","X-Elastic-Product"))response.headers().firstValue(name).ifPresent(value->exchange.getResponseHeaders().set(name,value));
            // 把当前合成响应字节写入真实 HTTP 响应体，让客户端读取受控上游结果。
            // 写出本地合成服务的 HTTP 状态和响应长度。
            exchange.sendResponseHeaders(response.statusCode(),response.body().length);exchange.getResponseBody().write(response.body());
        // 启动本地合成服务或独立测试工作进程。
        }});server.start();
        // 创建 ES HTTP 传输层与 JSON 映射。
        // 创建真实 ES 客户端。
        transport=new RestClientTransport(RestClient.builder(new HttpHost("127.0.0.1",server.getAddress().getPort())).setRequestConfigCallback(c->c.setConnectTimeout(1000).setSocketTimeout(1000)).build(),new JacksonJsonpMapper());client=new ElasticsearchClient(transport);
    }
    // 释放测试创建的连接、传输层或线程资源。
    // 关闭当前资源或释放并发许可证。
    // 停止本用例创建的服务或故障进程。
    // 请求中断测试线程池任务并关闭执行器。
    // 按 (!threads.awaitTermination(10,TimeUnit.SECONDS) 条件决定是否处理当前请求或退出等待。
    @Override public void close()throws Exception{transport.close();server.stop(0);threads.shutdownNow();if(!threads.awaitTermination(10,TimeUnit.SECONDS))throw new IllegalStateException("Synthetic proxy did not close.");upstream.close();}
}
