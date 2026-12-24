package io.github.qinwuse.milinkbridge.app;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import java.io.File;
import java.io.RandomAccessFile;

/**
 * Root-side audio recorder used by the experimental iPhone call recording
 * daemon. It is started through app_process as uid 0 so AudioRecord can use
 * the privileged VOICE_CALL source, then falls back to VOICE_COMMUNICATION /
 * MIC when the ROM rejects it.
 *
 * <p>Args: {@code output.wav stop-file}. The daemon creates the stop file to
 * request a graceful finish; the WAV header is also refreshed every second so
 * an unexpected kill still leaves a playable file.
 */
public final class CallRecorderMain {
    private CallRecorderMain() {
    }

    public static void main(String[] args) {
        if (args == null || args.length < 2) {
            System.out.println("RECORDER_ERROR usage: CallRecorderMain <output.wav> <stop-file>");
            return;
        }
        File output = new File(args[0]);
        File stopFile = new File(args[1]);
        if (stopFile.exists()) stopFile.delete();
        File parent = output.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();

        int[] sources = {
                MediaRecorder.AudioSource.VOICE_CALL,
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MediaRecorder.AudioSource.MIC
        };
        int[] rates = {16000, 44100, 8000};

        AudioRecord recorder = null;
        int chosenSource = -1;
        int chosenRate = 16000;
        int bufferBytes = 4096;
        for (int source : sources) {
            for (int rate : rates) {
                AudioRecord candidate = null;
                try {
                    int min = AudioRecord.getMinBufferSize(
                            rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    if (min <= 0) min = 3200;
                    int size = Math.max(min * 2, 4096);
                    candidate = new AudioRecord(
                            source,
                            rate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            size);
                    if (candidate.getState() != AudioRecord.STATE_INITIALIZED) {
                        candidate.release();
                        continue;
                    }
                    candidate.startRecording();
                    if (candidate.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                        candidate.release();
                        continue;
                    }
                    recorder = candidate;
                    chosenSource = source;
                    chosenRate = rate;
                    bufferBytes = Math.max(rate / 5 * 2, 3200); // about 200 ms
                    break;
                } catch (Throwable error) {
                    if (candidate != null) {
                        try {
                            candidate.release();
                        } catch (Throwable ignored) {
                        }
                    }
                    System.out.println("RECORDER_SOURCE_FAIL source=" + source
                            + " rate=" + rate + " error=" + error);
                }
            }
            if (recorder != null) break;
        }
        if (recorder == null) {
            System.out.println("RECORDER_ERROR no usable audio source");
            return;
        }

        RandomAccessFile raf = null;
        long dataBytes = 0L;
        try {
            raf = new RandomAccessFile(output, "rw");
            raf.setLength(0);
            writeHeader(raf, chosenRate, 0L);
            System.out.println("RECORDER_START source=" + chosenSource
                    + " rate=" + chosenRate + " output=" + output);
            System.out.flush();

            byte[] buffer = new byte[bufferBytes];
            long startedAt = System.currentTimeMillis();
            long lastHeaderAt = startedAt;
            // Hard stop after four hours in case the relay flag gets stuck.
            long maxDurationMs = 4L * 60L * 60L * 1000L;
            while (!stopFile.exists()) {
                int read = recorder.read(buffer, 0, buffer.length);
                if (read > 0) {
                    raf.seek(44L + dataBytes);
                    raf.write(buffer, 0, read);
                    dataBytes += read;
                } else if (read < 0) {
                    break;
                }
                long now = System.currentTimeMillis();
                if (now - lastHeaderAt >= 1000L) {
                    writeHeader(raf, chosenRate, dataBytes);
                    lastHeaderAt = now;
                }
                if (now - startedAt >= maxDurationMs) break;
            }
            writeHeader(raf, chosenRate, dataBytes);
        } catch (Throwable error) {
            System.out.println("RECORDER_ERROR " + error);
        } finally {
            try {
                recorder.stop();
            } catch (Throwable ignored) {
            }
            try {
                recorder.release();
            } catch (Throwable ignored) {
            }
            if (raf != null) {
                try {
                    writeHeader(raf, chosenRate, dataBytes);
                } catch (Throwable ignored) {
                }
                try {
                    raf.close();
                } catch (Throwable ignored) {
                }
            }
            System.out.println("RECORDER_DONE bytes=" + dataBytes + " output=" + output);
            System.out.flush();
        }
    }

    private static void writeHeader(RandomAccessFile raf, int rate, long dataBytes) throws Exception {
        long longData = Math.min(dataBytes, 0xFFFFFFFFL);
        raf.seek(0);
        raf.writeBytes("RIFF");
        writeIntLE(raf, (int) Math.min(36L + longData, 0xFFFFFFFFL));
        raf.writeBytes("WAVE");
        raf.writeBytes("fmt ");
        writeIntLE(raf, 16);           // PCM fmt chunk size
        writeShortLE(raf, 1);          // PCM
        writeShortLE(raf, 1);          // mono
        writeIntLE(raf, rate);
        writeIntLE(raf, rate * 2);     // byte rate (16-bit mono)
        writeShortLE(raf, 2);          // block align
        writeShortLE(raf, 16);         // bits per sample
        raf.writeBytes("data");
        writeIntLE(raf, (int) longData);
    }

    private static void writeIntLE(RandomAccessFile raf, int value) throws Exception {
        raf.write(value & 0xFF);
        raf.write((value >> 8) & 0xFF);
        raf.write((value >> 16) & 0xFF);
        raf.write((value >> 24) & 0xFF);
    }

    private static void writeShortLE(RandomAccessFile raf, int value) throws Exception {
        raf.write(value & 0xFF);
        raf.write((value >> 8) & 0xFF);
    }
}