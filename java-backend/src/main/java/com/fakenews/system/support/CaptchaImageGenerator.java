package com.fakenews.system.support;

import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class CaptchaImageGenerator {

    private static final int WIDTH = 132;
    private static final int HEIGHT = 44;

    public String generateDataUrl(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();

        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            paintBackground(graphics);
            paintNoise(graphics);
            paintCode(graphics, code);
            paintDots(graphics);
        } finally {
            graphics.dispose();
        }

        return "data:image/png;base64," + encode(image);
    }

    private void paintBackground(Graphics2D graphics) {
        GradientPaint paint = new GradientPaint(0, 0, new Color(248, 239, 226), WIDTH, HEIGHT, new Color(237, 246, 244));
        graphics.setPaint(paint);
        graphics.fillRoundRect(0, 0, WIDTH, HEIGHT, 16, 16);
        graphics.setColor(new Color(203, 184, 168));
        graphics.setStroke(new BasicStroke(1.2f));
        graphics.drawRoundRect(0, 0, WIDTH - 1, HEIGHT - 1, 16, 16);
    }

    private void paintNoise(Graphics2D graphics) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int index = 0; index < 5; index++) {
            graphics.setColor(new Color(random.nextInt(120, 210), random.nextInt(120, 210), random.nextInt(120, 210), 150));
            graphics.setStroke(new BasicStroke(1.6f));
            int x1 = random.nextInt(WIDTH / 4);
            int y1 = random.nextInt(HEIGHT);
            int x2 = random.nextInt(WIDTH);
            int y2 = random.nextInt(HEIGHT);
            graphics.drawLine(x1, y1, x2, y2);
        }
    }

    private void paintCode(Graphics2D graphics, String code) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        graphics.setFont(new Font("Arial", Font.BOLD, 28));

        for (int index = 0; index < code.length(); index++) {
            AffineTransform origin = graphics.getTransform();
            double angle = Math.toRadians(random.nextInt(-18, 19));
            graphics.rotate(angle, 24 + index * 24, 26);
            graphics.setColor(new Color(random.nextInt(35, 125), random.nextInt(50, 110), random.nextInt(45, 110)));
            graphics.drawString(String.valueOf(code.charAt(index)), 16 + index * 24, 31 + random.nextInt(-2, 3));
            graphics.setTransform(origin);
        }
    }

    private void paintDots(Graphics2D graphics) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int index = 0; index < 28; index++) {
            graphics.setColor(new Color(random.nextInt(120, 220), random.nextInt(120, 220), random.nextInt(120, 220), 170));
            int size = random.nextInt(2, 5);
            graphics.fillOval(random.nextInt(WIDTH), random.nextInt(HEIGHT), size, size);
        }
    }

    private String encode(BufferedImage image) {
        try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", outputStream);
            return Base64.getEncoder().encodeToString(outputStream.toByteArray());
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to encode captcha image.", ex);
        }
    }
}
