package com.example.smartmall.integration;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.json.jackson.JacksonJsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;

/** Forwards actual ES operations; deliberately drops alias-update responses after ES applies them. */
final class ProductPublicationResponseLossFixture implements AutoCloseable {
    final AtomicInteger aliasUpdates=new AtomicInteger();
    final ExecutorService threads=Executors.newCachedThreadPool();
    final HttpClient upstream=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    final HttpServer server;
    final RestClientTransport transport;
    final ElasticsearchClient client;
    ProductPublicationResponseLossFixture()throws Exception{
        String origin="http://"+ProductPublicationIT.ES.getHost()+":"+ProductPublicationIT.ES.getMappedPort(9200);
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.setExecutor(threads);
        server.createContext("/",exchange->{try(exchange){
            byte[] body=exchange.getRequestBody().readAllBytes();
            var request=HttpRequest.newBuilder(URI.create(origin+exchange.getRequestURI())).timeout(Duration.ofSeconds(5))
                    .header("Content-Type","application/json").method(exchange.getRequestMethod(),HttpRequest.BodyPublishers.ofByteArray(body)).build();
            HttpResponse<byte[]> response;
            try{response=upstream.send(request,HttpResponse.BodyHandlers.ofByteArray());}catch(InterruptedException e){Thread.currentThread().interrupt();throw new java.io.IOException("Synthetic proxy interrupted");}
            if(exchange.getRequestURI().getPath().equals("/_aliases")&&exchange.getRequestMethod().equals("POST")){aliasUpdates.incrementAndGet();return;}
            for(String name:java.util.List.of("Content-Type","X-Elastic-Product"))response.headers().firstValue(name).ifPresent(value->exchange.getResponseHeaders().set(name,value));
            exchange.sendResponseHeaders(response.statusCode(),response.body().length);exchange.getResponseBody().write(response.body());
        }});server.start();
        transport=new RestClientTransport(RestClient.builder(new HttpHost("127.0.0.1",server.getAddress().getPort())).setRequestConfigCallback(c->c.setConnectTimeout(1000).setSocketTimeout(1000)).build(),new JacksonJsonpMapper());client=new ElasticsearchClient(transport);
    }
    @Override public void close()throws Exception{transport.close();server.stop(0);threads.shutdownNow();if(!threads.awaitTermination(10,TimeUnit.SECONDS))throw new IllegalStateException("Synthetic proxy did not close.");upstream.close();}
}
