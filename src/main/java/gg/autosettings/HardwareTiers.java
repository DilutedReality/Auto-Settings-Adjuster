package gg.autosettings;

/**
 * Turns the detected hardware into the 0..3 tiers SmartTune works with. No Minecraft classes here, so the
 * whole hardware -> settings path can be tested offline for any PC (the AutoMatrix test program).
 */
public final class HardwareTiers {
  private HardwareTiers() {}

  /**
   * Memory to suggest for the game: what this many mods need, as far as the PC can spare it (0 = do not suggest).
   * A very big pack (300+ mods) gets 10 GB on a 24 GB PC, a light game 4 GB.
   */
  public static int suggestedRamGb(int mods, double systemGb) {
    int want = mods >= 300 ? 10 : mods >= 150 ? 8 : mods >= 75 ? 6 : 4;
    // a PC reports less than what is built in (a part is reserved): 15.3 to 15.8 of 16 GB, 23.7 of 24 GB
    int room = systemGb >= 22 ? 10 : systemGb >= 14.5 ? 8 : systemGb >= 11 ? 6 : 0;
    return Math.min(want, room);
  }

  /** Graphics card class from the OpenGL renderer string: 0 integrated/weak, 1 entry, 2 mid-range, 3 strong. */
  public static int gpuTier(String gpu) {
    String g = gpu.toUpperCase(java.util.Locale.ROOT);
    // 3: RTX 3060 Ti / 4060 Ti / 2080 Ti-class and up
    if (g.matches(".*RTX\\s*(40[7-9]0|4060\\s*TI|50[6-9]0|30[7-9]0|3060\\s*TI|2080\\s*(TI|SUPER)|A[4-6]000|[2-6]000\\s*ADA).*")
        || g.matches(".*RX\\s*(6[7-9][0-9]0|7[7-9][0-9]0|9[0-9]{3}).*") || g.matches(".*ARC.*\\bB[7-9][0-9]0\\b.*")) return 3;
    // 2: RTX 2060 / 3060 / 4060, GTX 1070-1080 and 1660 Super/Ti, RX 5600-6600 / 7600, Arc A580-A770 and B570-B580
    if (g.matches(".*RTX\\s*(20[6-8]0|3050|3060|4050|4060|5050).*") || g.matches(".*GTX\\s*(10[7-8]0|1660\\s*(TI|SUPER)).*")
        || g.matches(".*RX\\s*(5[6-7]00|66[0-9]0|76[0-9]0|VEGA\\s*(56|64)).*") || g.matches(".*ARC.*\\b(A[5-7][0-9]0|B[5-6][0-9]0)\\b.*")) return 2;
    // 1: GTX 1650 / 1660 / 1050-1060 / 970-980, RTX 2050, RX 460-590 / 5500 / 6400-6500
    if (g.matches(".*GTX\\s*(16[0-9]0|10[5-6]0|9[6-8]0).*") || g.matches(".*RTX\\s*2050.*")
        || g.matches(".*RX\\s*(4[6-8]0|5[5-9]0|5500|6400|6500).*") || g.matches(".*(QUADRO|RADEON PRO).*")) return 1;
    // 0: integrated graphics
    if (g.contains("INTEL") || g.contains("UHD") || g.contains("IRIS") || g.contains("VEGA") || g.contains("APPLE")
        || g.matches(".*RADEON\\(TM\\)\\s*(GRAPHICS|R[0-9]).*") || g.matches(".*RADEON\\s*(610M|660M)\\b.*")
        || g.matches(".*GEFORCE\\s+MX\\s*\\d+.*") || g.contains("MESA") || g.contains("LLVMPIPE")) return 0;
    return 1;
  }

  public static boolean isMobileGpu(String gpu) {
    String g = gpu.toUpperCase(java.util.Locale.ROOT);
    return g.contains("LAPTOP") || g.contains("MOBILE") || g.contains("MAX-Q") || g.contains("MAX Q")
        || g.matches(".*GEFORCE\\s+MX\\s*\\d+.*")
        || g.matches(".*(GTX|RTX)\\s*\\d{3,4}\\s*M\\b.*") || g.matches(".*\\bRX\\s*\\d{3,4}\\s*M\\b.*")
        || g.matches(".*\\bRX\\s*\\d{3,4}S\\b.*");
  }

  /**
   * Laptop chips run on a smaller power budget, so they get one class lower - except RTX xx60 and up from the
   * 30/40/50 series, which land close to their desktop namesakes (a 4060 laptop is about a desktop 3060).
   */
  public static boolean laptopPenalty(String gpu) {
    if (!isMobileGpu(gpu)) return false;
    String g = gpu.toUpperCase(java.util.Locale.ROOT);
    return !g.matches(".*RTX\\s*[3-5]0[6-9]0.*");
  }

  /** gpuTier with the laptop step already applied: what Auto actually uses. */
  public static int effectiveGpuTier(String gpu) {
    int t = gpuTier(gpu);
    return laptopPenalty(gpu) && t > 0 ? t - 1 : t;
  }

  /** CPU class from the number of hardware threads. */
  public static int cpuTier(int threads) {
    return threads <= 4 ? 0 : threads <= 6 ? 1 : threads <= 8 ? 2 : 3;
  }

  /**
   * Memory class from the game's memory (heap) and the PC's total memory (-1 if unknown). The heap decides; the
   * PC's total only caps it when there's too little left for Windows and other programs.
   */
  public static int ramTier(double heapGb, double systemGb) {
    return ramTier(heapGb, systemGb, 250);
  }

  /**
   * The same, for a game with this many mods. The steps above are for a big pack (250 mods and more); a lighter game
   * needs less memory for the same view, so its memory counts for more: 4 GB with 50 mods is like 8 GB with 300.
   */
  public static int ramTier(double heapGb, double systemGb, int mods) {
    double need = mods >= 250 ? 1.0 : mods >= 150 ? 0.8 : mods >= 75 ? 0.65 : 0.5;
    double h = heapGb / need;
    int r = h < 4.5 ? 0 : h < 6.5 ? 1 : h < 9 ? 2 : 3;
    if (systemGb > 0 && systemGb < 8.5) r = Math.min(r, 0);
    else if (systemGb > 0 && systemGb < 12.5) r = Math.min(r, 1);
    else if (systemGb > 0 && systemGb < 16.5) r = Math.min(r, 2);
    return r;
  }
}
