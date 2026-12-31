package com.civicfix.demo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Random;
import javax.imageio.ImageIO;

/** Simple drawings for the demo, so that no real street, person or stock photo is needed. */
final class DemoPictures {

    enum Scene { POTHOLE, TREE, LIGHT, WIRE, GARBAGE, LEAK, DRAIN }

    private static final int W = 960;
    private static final int H = 720;
    private static final int ROAD = 470;

    private DemoPictures() {}

    static byte[] draw(Scene scene, boolean repaired, long seed) {
        Random random = new Random(seed);
        boolean night = scene == Scene.LIGHT;
        BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        street(g, random, night);
        switch (scene) {
            case POTHOLE -> pothole(g, repaired, random);
            case TREE -> tree(g, repaired);
            case LIGHT -> light(g, repaired);
            case WIRE -> wire(g, repaired);
            case GARBAGE -> garbage(g, repaired, random);
            case LEAK -> leak(g, repaired);
            case DRAIN -> drain(g, repaired);
        }
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRoundRect(16, H - 52, 190, 36, 10, 10);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 20));
        g.drawString("Demo drawing", 38, H - 27);
        g.dispose();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "jpg", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void street(Graphics2D g, Random random, boolean night) {
        g.setPaint(night
                ? new GradientPaint(0, 0, new Color(0x141c33), 0, ROAD, new Color(0x3a3f5c))
                : new GradientPaint(0, 0, new Color(0x9cc7e8), 0, ROAD, new Color(0xf3e3c8)));
        g.fillRect(0, 0, W, ROAD);
        Color[] walls = {new Color(0xe0b98c), new Color(0xcf8f74), new Color(0xe9d7a5), new Color(0xa9b8a0), new Color(0xd9c3cf)};
        for (int x = -random.nextInt(60); x < W;) {
            int width = 130 + random.nextInt(110);
            int top = 130 + random.nextInt(150);
            Color wall = walls[random.nextInt(walls.length)];
            g.setColor(night ? wall.darker().darker().darker() : wall);
            g.fillRect(x, top, width, ROAD - 40 - top);
            for (int wy = top + 24; wy < ROAD - 100; wy += 58) {
                for (int wx = x + 20; wx < x + width - 34; wx += 48) {
                    g.setColor(night ? (random.nextInt(4) == 0 ? new Color(0xf2cf7a) : new Color(0x23283c)) : new Color(0x5d6f80));
                    g.fillRect(wx, wy, 24, 32);
                }
            }
            x += width + 4;
        }
        g.setColor(night ? new Color(0x4a4a50) : new Color(0xc9c4ba));
        g.fillRect(0, ROAD - 40, W, 40);
        g.setColor(night ? new Color(0x26262b) : new Color(0x5a5c62));
        g.fillRect(0, ROAD, W, H - ROAD);
        g.setColor(new Color(255, 255, 255, night ? 90 : 190));
        for (int x = 20; x < W; x += 170) {
            g.fillRect(x, 640, 90, 10);
        }
    }

    private static void pothole(Graphics2D g, boolean repaired, Random random) {
        if (repaired) {
            g.setColor(new Color(0x3f4147));
            g.fillRoundRect(330, 520, 330, 105, 24, 24);
            return;
        }
        Path2D hole = new Path2D.Double();
        for (int i = 0; i < 18; i++) {
            double angle = 2 * Math.PI * i / 18;
            double size = 0.85 + random.nextDouble() * 0.3;
            double x = 490 + 165 * size * Math.cos(angle);
            double y = 570 + 55 * size * Math.sin(angle);
            if (i == 0) hole.moveTo(x, y); else hole.lineTo(x, y);
        }
        hole.closePath();
        g.setColor(new Color(0x2a2724));
        g.fill(hole);
        g.setColor(new Color(0x8a7a66));
        g.setStroke(new BasicStroke(7));
        g.draw(hole);
        g.setColor(new Color(0x5b7f96));
        g.fill(new Ellipse2D.Double(410, 560, 150, 34));
    }

    private static void tree(Graphics2D g, boolean repaired) {
        g.setColor(new Color(0x6a4a2f));
        if (repaired) {
            g.fillRect(660, ROAD - 66, 44, 40);
            g.setColor(new Color(0xc99d6a));
            g.fill(new Ellipse2D.Double(660, ROAD - 74, 44, 18));
            return;
        }
        g.setStroke(new BasicStroke(38, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(190, 600, 700, 500);
        g.setColor(new Color(0x3f7a3a));
        int[][] leaves = {{120, 520, 180}, {210, 480, 170}, {90, 590, 150}, {280, 560, 140}};
        for (int[] l : leaves) g.fill(new Ellipse2D.Double(l[0], l[1], l[2], l[2] * 0.7));
    }

    private static void light(Graphics2D g, boolean repaired) {
        if (repaired) {
            Path2D beam = new Path2D.Double();
            beam.moveTo(560, 150);
            beam.lineTo(270, 700);
            beam.lineTo(850, 700);
            beam.closePath();
            g.setPaint(new GradientPaint(560, 150, new Color(255, 226, 140, 210), 560, 700, new Color(255, 226, 140, 40)));
            g.fill(beam);
        }
        g.setColor(new Color(0x8d939c));
        g.fillRect(690, 130, 16, ROAD - 150);
        g.setStroke(new BasicStroke(12, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(698, 134, 575, 134);
        g.setColor(repaired ? new Color(0xffe9a8) : new Color(0x3b3f48));
        g.fill(new Arc2D.Double(520, 118, 90, 50, 180, 180, Arc2D.PIE));
    }

    private static void wire(Graphics2D g, boolean repaired) {
        g.setColor(new Color(0x6d6256));
        g.fillRect(230, 70, 22, ROAD - 90);
        g.fillRect(180, 110, 122, 12);
        g.setColor(new Color(0x1f2023));
        g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.QuadCurve2D.Double(300, 116, 620, 210, 960, 110));
        if (!repaired) {
            g.draw(new java.awt.geom.CubicCurve2D.Double(186, 116, 80, 330, 420, 420, 470, 575));
            g.setColor(new Color(0xffb300));
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * i / 4;
                g.drawLine(470 + (int) (16 * Math.cos(a)), 580 + (int) (16 * Math.sin(a)),
                        470 + (int) (44 * Math.cos(a)), 580 + (int) (44 * Math.sin(a)));
            }
        }
    }

    private static void garbage(Graphics2D g, boolean repaired, Random random) {
        g.setColor(new Color(0x2f6b4f));
        g.fillRoundRect(660, ROAD - 130, 130, 130, 12, 12);
        g.setColor(new Color(0x24523d));
        g.fillRoundRect(648, ROAD - 148, 154, 26, 12, 12);
        if (repaired) {
            return;
        }
        Color[] bags = {new Color(0x25272b), new Color(0x3d5a80), new Color(0xd8d3c8), new Color(0x6b2737), new Color(0xc28f3c)};
        for (int i = 0; i < 26; i++) {
            int x = 300 + random.nextInt(360);
            int size = 50 + random.nextInt(50);
            int y = ROAD + 70 - random.nextInt(Math.max(1, 130 - Math.abs(480 - x) / 2)) - size / 2;
            g.setColor(bags[random.nextInt(bags.length)]);
            g.fill(new Ellipse2D.Double(x, y, size, size * 0.8));
        }
    }

    private static void leak(Graphics2D g, boolean repaired) {
        if (!repaired) {
            g.setColor(new Color(0x6fa9cc));
            g.fill(new Ellipse2D.Double(250, 545, 480, 110));
            g.setColor(new Color(0xc4e3f3));
            g.setStroke(new BasicStroke(9, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int side : new int[] {-120, -60, 0, 60, 120}) {
                g.draw(new java.awt.geom.QuadCurve2D.Double(490, 520, 490 + side * 0.6, 340, 490 + side, 560));
            }
        }
        g.setColor(new Color(0x9c5a3c));
        g.fillRect(180, 500, 600, 34);
        g.setColor(new Color(0x7a4530));
        g.fillRect(450, 490, 80, 54);
    }

    private static void drain(Graphics2D g, boolean repaired) {
        if (!repaired) {
            g.setColor(new Color(0x5d5a3c));
            g.fill(new Ellipse2D.Double(200, 500, 560, 150));
        }
        g.setColor(new Color(0x2c2e33));
        g.fillRoundRect(370, 535, 240, 80, 12, 12);
        g.setColor(new Color(0x8e939b));
        for (int x = 385; x < 600; x += 30) g.fillRect(x, 541, 12, 68);
        if (!repaired) {
            g.setColor(new Color(0x7b7443));
            g.fill(new Ellipse2D.Double(400, 520, 110, 60));
            g.setColor(new Color(0x9fa87a));
            g.fill(new Ellipse2D.Double(490, 560, 90, 44));
        }
    }
}
