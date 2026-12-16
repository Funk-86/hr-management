package com.funk.hrmanagement.module.workflow;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static java.nio.charset.StandardCharsets.US_ASCII;

/** 只监听本机随机端口。拒绝第一次连接，在重试时接收一封完整的 SMTP 邮件。 */
final class LocalSmtp implements AutoCloseable {
    private final ServerSocket socket;
    private final CompletableFuture<MimeMessage> received = new CompletableFuture<>();

    LocalSmtp() throws IOException {
        socket = new ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"));
        socket.setSoTimeout(10000);
        var listener = new Thread(this::accept, "test-workflow-smtp");
        listener.setDaemon(true);
        listener.start();
    }

    JavaMailSenderImpl sender() {
        var sender = new JavaMailSenderImpl();
        sender.setHost("127.0.0.1");
        sender.setPort(socket.getLocalPort());
        sender.getJavaMailProperties().put("mail.smtp.timeout", "5000");
        sender.getJavaMailProperties().put("mail.smtp.connectiontimeout", "5000");
        return sender;
    }

    MimeMessage message() throws Exception {
        return received.get(10, TimeUnit.SECONDS);
    }

    private void accept() {
        try {
            try (var first = socket.accept()) {
                first.getOutputStream().write("421 Temporarily unavailable\r\n".getBytes(US_ASCII));
            }
            try (var client = socket.accept();
                 var in = new BufferedReader(new InputStreamReader(client.getInputStream(), US_ASCII));
                 var out = new PrintWriter(client.getOutputStream(), true, US_ASCII)) {
                client.setSoTimeout(5000);
                out.print("220 localhost ready\r\n");
                out.flush();
                String command;
                while ((command = in.readLine()) != null) {
                    if ("QUIT".equals(command)) {
                        out.print("221 bye\r\n");
                        out.flush();
                        return;
                    }
                    if ("DATA".equals(command)) {
                        out.print("354 start mail input\r\n");
                        out.flush();
                        var data = new ByteArrayOutputStream();
                        String line;
                        while ((line = in.readLine()) != null && !line.equals(".")) {
                            if (line.startsWith("..")) line = line.substring(1);
                            data.write((line + "\r\n").getBytes(US_ASCII));
                        }
                        received.complete(new MimeMessage(Session.getInstance(new Properties()),
                                new ByteArrayInputStream(data.toByteArray())));
                    }
                    out.print("250 OK\r\n");
                    out.flush();
                }
            }
        } catch (Exception failure) {
            received.completeExceptionally(failure);
        }
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
