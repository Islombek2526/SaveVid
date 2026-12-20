package uz.ovoz.app;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Yangi modelni o'rnatish: noto'g'ri fayllar rad etiladi, xatoda va ilova yopilib qolganda eski model saqlanadi. */
public class ModelInstallTest {
    File d;

    @Before public void setUp() throws Exception { d = Files.createTempDirectory("piper").toFile(); }

    static byte[] fakeModel(byte fill) {
        byte[] b = new byte[6_000_000];
        Arrays.fill(b, fill);
        b[0] = 0x08;
        byte[] n1 = "input_lengths".getBytes(StandardCharsets.US_ASCII), n2 = "scales".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(n1, 0, b, 100, n1.length);
        System.arraycopy(n2, 0, b, 300, n2.length);
        return b;
    }

    static void write(File f, byte[] b) throws Exception { try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); } }
    static byte[] read(File f) throws Exception { return Files.readAllBytes(f.toPath()); }

    String err(byte[] input, Local.Check check) {
        try { Local.install(d, new ByteArrayInputStream(input), check); return null; }
        catch (Exception e) { return e.getMessage(); }
    }

    static byte[] zip(String[] names, byte[][] data) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bo)) {
            for (int i = 0; i < names.length; i++) { z.putNextEntry(new ZipEntry(names[i])); z.write(data[i]); z.closeEntry(); }
        }
        return bo.toByteArray();
    }

    void assertClean() {
        assertFalse(new File(d, Local.TMP).exists());
        assertFalse(new File(d, Local.PENDING).exists());
        assertFalse(new File(d, Local.OLD).exists());
    }

    @Test public void rejectsWrongFilesAndKeepsCurrentModel() throws Exception {
        byte[] current = fakeModel((byte) 7);
        write(new File(d, Local.CUSTOM), current);
        Local.Check never = () -> fail("tekshiruvgacha yetmasligi kerak");
        assertTrue(err("{\"audio\":{}}".getBytes(StandardCharsets.UTF_8), never).contains(".json"));
        assertTrue(err(new byte[1000], never).contains("juda kichik"));
        byte[] video = fakeModel((byte) 1);
        video[0] = 0x00;
        assertTrue(err(video, never).contains("Piper ovoz modeli emas"));
        byte[] noNames = new byte[6_000_000];
        noNames[0] = 0x08;
        assertTrue(err(noNames, never).contains("Piper ovoz modeli emas"));
        assertTrue(err(new byte[]{'P', 'K', 7, 8, 1, 2}, never).contains(".z01"));
        assertTrue(err(zip(new String[]{"readme.txt"}, new byte[][]{{1}}), never).contains("topilmadi"));
        assertArrayEquals(current, read(new File(d, Local.CUSTOM)));
        assertClean();
    }

    @Test public void installsPlainAndZippedModelWithMetadata() throws Exception {
        byte[] m = fakeModel((byte) 5);
        int[] calls = {0};
        assertNull(err(m, () -> calls[0]++));
        assertEquals(1, calls[0]);
        byte[] got = read(new File(d, Local.CUSTOM));
        assertArrayEquals(m, Arrays.copyOf(got, m.length));
        String tail = new String(got, m.length, got.length - m.length, StandardCharsets.ISO_8859_1);
        for (String k : new String[]{"model_type", "vits", "comment", "piper", "has_espeak", "sample_rate", "22050"})
            assertTrue(k, tail.contains(k));
        assertClean();

        byte[] m2 = fakeModel((byte) 6);
        assertNull(err(zip(new String[]{"papka/", "papka/uz_UZ-ovoz-medium.onnx.json", "papka/uz_UZ-ovoz-medium.ONNX"},
                new byte[][]{{}, "{}".getBytes(), m2}), () -> {}));
        assertArrayEquals(m2, Arrays.copyOf(read(new File(d, Local.CUSTOM)), m2.length));
        assertClean();
    }

    @Test public void failedCheckRestoresPreviousModel() throws Exception {
        byte[] current = fakeModel((byte) 7);
        write(new File(d, Local.CUSTOM), current);
        String e = err(fakeModel((byte) 9), () -> { throw new UnsatisfiedLinkError("sinov"); });
        assertNotNull(e);
        assertTrue(e, e.startsWith("Model ochilmadi"));
        assertArrayEquals(current, read(new File(d, Local.CUSTOM)));
        assertClean();

        // oldin maxsus model bo'lmagan bo'lsa — hech narsa qolmaydi (asl model ishlatiladi)
        new File(d, Local.CUSTOM).delete();
        assertNotNull(err(fakeModel((byte) 9), () -> { throw new RuntimeException("x"); }));
        assertFalse(new File(d, Local.CUSTOM).exists());
        assertClean();
    }

    @Test public void recoverAfterCrashDuringCheck() throws Exception {
        byte[] good = fakeModel((byte) 3), bad = fakeModel((byte) 4);
        File custom = new File(d, Local.CUSTOM);
        // 1) eski model custom.old ga ko'chirilgan, yangisi tekshirilayotganda ilova yopilgan
        write(new File(d, Local.OLD), good);
        write(custom, bad);
        write(new File(d, Local.PENDING), "1".getBytes());
        write(new File(d, Local.TMP), new byte[10]);
        assertTrue(Local.recover(d));
        assertArrayEquals(good, read(custom));
        assertClean();
        // 2) eski model hali ko'chirilmagan paytda yopilgan — eski model joyida qoladi
        write(new File(d, Local.PENDING), "1".getBytes());
        assertTrue(Local.recover(d));
        assertArrayEquals(good, read(custom));
        // 3) avval maxsus model yo'q edi — tekshirilmagan yangi model o'chiriladi
        write(custom, bad);
        write(new File(d, Local.PENDING), "0".getBytes());
        assertTrue(Local.recover(d));
        assertFalse(custom.exists());
        // 4) belgi yo'q — hech narsa qilinmaydi
        assertFalse(Local.recover(d));
    }

    @Test public void recoverDoesNothingWhileImporting() throws Exception {
        write(new File(d, Local.TMP), new byte[10]);
        write(new File(d, Local.PENDING), "0".getBytes());
        Local.importing = true;
        try { assertFalse(Local.recover(d)); } finally { Local.importing = false; }
        assertTrue(new File(d, Local.TMP).exists());
    }

    @Test public void scanFindsNamesAcrossChunkBoundaries() throws Exception {
        byte[] hay = "xxxxinput_lengthsyyyyscales".getBytes(StandardCharsets.US_ASCII);
        for (int cut = 1; cut < hay.length; cut++) {
            Local.Scan s = new Local.Scan("input_lengths", "scales");
            s.feed(Arrays.copyOfRange(hay, 0, cut), cut);
            s.feed(Arrays.copyOfRange(hay, cut, hay.length), hay.length - cut);
            assertTrue("cut=" + cut, s.all());
        }
        Local.Scan neg = new Local.Scan("input_lengths", "scales");
        byte[] rnd = new byte[3_000_000];
        new Random(2).nextBytes(rnd);
        neg.feed(rnd, rnd.length);
        assertFalse(neg.all());
        Local.Scan over = new Local.Scan("scales");
        byte[] t = "scalescalesx".getBytes(StandardCharsets.US_ASCII);
        over.feed(t, t.length);
        assertTrue(over.all());
    }

    @Test public void bundledModelPassesTheSameChecks() throws Exception {
        File model = new File("src/main/assets/piper/model.onnx");
        assertTrue(model.length() > 60_000_000);
        Local.Scan s = new Local.Scan("input_lengths", "scales");
        byte[] buf = new byte[1 << 16];
        int first;
        try (InputStream in = new FileInputStream(model)) {
            first = in.read();
            int r;
            while ((r = in.read(buf)) > 0) s.feed(buf, r);
        }
        assertEquals(0x08, first);
        assertTrue(s.all());
    }

    @Test public void everyListedEspeakFileExists() throws Exception {
        List<String> lines = Files.readAllLines(new File("src/main/assets/piper/files.txt").toPath(), StandardCharsets.UTF_8);
        assertEquals(373, lines.size());
        for (String l : lines) assertTrue(l, new File("src/main/assets/piper/" + l.trim()).isFile());
        assertTrue(lines.contains("espeak-ng-data/en_dict"));   // "—" kabi belgilar uchun kerak
        assertTrue(lines.contains("espeak-ng-data/uz_dict"));
    }

    @Test public void metaBytesMatchProtobuf() {
        StringBuilder hex = new StringBuilder();
        for (byte b : Local.meta("model_type", "vits")) hex.append(String.format("%02x", b));
        assertEquals("72120a0a6d6f64656c5f74797065120476697473", hex.toString());
    }
}
