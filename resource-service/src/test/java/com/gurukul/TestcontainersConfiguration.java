package com.gurukul;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    MongoDBContainer mongoDbContainer() {
        return new MongoDBContainer(DockerImageName.parse("mongo:8"));
    }

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbitContainer() {
        return new RabbitMQContainer(DockerImageName.parse("rabbitmq:4-management-alpine"));
    }

    @Bean
    GenericContainer<?> rocketChatContainer() {
        return new GenericContainer<>(DockerImageName.parse("eclipse-temurin:27-jdk-alpine"))
                .withCopyFileToContainer(
                        MountableFile.forClasspathResource("rocketchat-mock/MockRocketChatServer.java"),
                        "/app/MockRocketChatServer.java")
                .withCommand("java", "/app/MockRocketChatServer.java")
                .withExposedPorts(3001)
                .waitingFor(Wait.forHttp("/api/v1/info").forStatusCode(200));
    }

    @Bean
    DynamicPropertyRegistrar rocketChatProperties(GenericContainer<?> rocketChatContainer) {
        return registry -> {
            String url = "http://" + rocketChatContainer.getHost() + ":" + rocketChatContainer.getMappedPort(3001);
            registry.add("app.rocketchat.enabled", () -> "true");
            registry.add("app.rocketchat.base-url", () -> url);
            registry.add("app.rocketchat.public-url", () -> url);
            registry.add("app.rocketchat.admin-user-id", () -> "rc-admin");
            registry.add("app.rocketchat.admin-token", () -> "rc-test-token");
        };
    }
}
