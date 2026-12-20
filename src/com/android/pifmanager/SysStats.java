package com.android.pifmanager;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

/**
 * Live CPU and GPU numbers for the Monitor tab. /proc/stat and the kgsl files need the module's
 * read rules (proc_stat, vendor_sysfs_kgsl, vendor_sysfs_kgsl_gpuclk); cpufreq is readable as is.
 * Every reader returns -1 (or null) when a file is missing or denied, so the UI shows "n/a".
 */
final class SysStats {
    static final int CORES = Runtime.getRuntime().availableProcessors();
    private static final String KGSL = "/sys/class/kgsl/kgsl-3d0/";

    private long[] prevTotal = new long[CORES + 1];
    private long[] prevIdle = new long[CORES + 1];

    /** Busy percent since the previous call: [0] = all cores, [1..CORES] = each core; null if denied. */
    float[] cpuLoad() {
        float[] load = new float[CORES + 1];
        boolean any = false;
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/stat"))) {
            String line;
            while ((line = r.readLine()) != null && line.startsWith("cpu")) {
                String[] f = line.trim().split("\\s+");
                int idx = f[0].equals("cpu") ? 0 : Integer.parseInt(f[0].substring(3)) + 1;
                if (idx > CORES || f.length < 6) continue;
                long total = 0;
                for (int i = 1; i < f.length && i <= 8; i++) total += Long.parseLong(f[i]); // user..steal
                long idle = Long.parseLong(f[4]) + Long.parseLong(f[5]); // idle + iowait
                long dt = total - prevTotal[idx], di = idle - prevIdle[idx];
                load[idx] = (prevTotal[idx] == 0 || dt <= 0) ? 0f : Math.max(0f, Math.min(100f, 100f * (dt - di) / dt));
                prevTotal[idx] = total;
                prevIdle[idx] = idle;
                any = true;
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return any ? load : null; // an offline core has no line and stays at 0
    }

    static long curFreqKHz(int core) {
        return readLong("/sys/devices/system/cpu/cpu" + core + "/cpufreq/scaling_cur_freq");
    }

    static long maxFreqKHz(int core) {
        return readLong("/sys/devices/system/cpu/cpu" + core + "/cpufreq/cpuinfo_max_freq");
    }

    static long gpuBusy() {
        return readLong(KGSL + "gpu_busy_percentage"); // "75 %"
    }

    static long gpuClkHz() {
        return readLong(KGSL + "gpuclk");
    }

    static long gpuMaxHz() {
        return readLong(KGSL + "max_gpuclk");
    }

    static long gpuTempMilliC() {
        return readLong(KGSL + "temp");
    }

    /** First integer in the file, or -1. */
    static long readLong(String path) {
        try (BufferedReader r = new BufferedReader(new FileReader(path))) {
            String s = r.readLine();
            if (s == null) return -1;
            int i = 0;
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
            int j = i;
            while (j < s.length() && (Character.isDigit(s.charAt(j)) || (j == i && s.charAt(j) == '-'))) j++;
            return j > i ? Long.parseLong(s.substring(i, j)) : -1;
        } catch (IOException | RuntimeException e) {
            return -1;
        }
    }
}
