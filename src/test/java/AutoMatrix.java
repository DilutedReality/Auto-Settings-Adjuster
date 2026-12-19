import gg.autosettings.GfxSettings;
import gg.autosettings.HardwareTiers;
import gg.autosettings.SmartTune;

/** Offline check of Auto's first picks for many PCs (same path as PerformancePresets.detect, minus the GL queries). */
public class AutoMatrix {
  record Pc(String label, String gpu, double vram, int threads, double sysGb, double heapGb, int w, int h) {}

  public static void main(String[] a) {
    Pc[] pcs = {
      new Pc("Old office laptop", "Intel(R) UHD Graphics 620", -1, 8, 8, 4, 1920, 1080),
      new Pc("Iris Xe laptop", "Intel(R) Iris(R) Xe Graphics", -1, 8, 16, 6, 1920, 1080),
      new Pc("Ryzen 5600G APU", "AMD Radeon(TM) Graphics", 2, 12, 16, 6, 1920, 1080),
      new Pc("Radeon 780M handheld", "AMD Radeon 780M Graphics", 4, 16, 16, 6, 1920, 1200),
      new Pc("Steam Deck", "AMD Custom GPU 0405 (radeonsi, vangogh, LLVM 15.0.7, DRM 3.54)", 1, 8, 16, 6, 1280, 800),
      new Pc("MX450 laptop", "NVIDIA GeForce MX450/PCIe/SSE2", 2, 8, 8, 4, 1920, 1080),
      new Pc("GTX 970 old desktop", "NVIDIA GeForce GTX 970/PCIe/SSE2", 4, 4, 8, 4, 1920, 1080),
      new Pc("GTX 1050 Ti budget", "NVIDIA GeForce GTX 1050 Ti/PCIe/SSE2", 4, 4, 8, 4, 1920, 1080),
      new Pc("GTX 1060 6GB", "NVIDIA GeForce GTX 1060 6GB/PCIe/SSE2", 6, 8, 16, 6, 1920, 1080),
      new Pc("RX 580", "Radeon RX 580 Series", 8, 6, 16, 6, 1920, 1080),
      new Pc("GTX 1650", "NVIDIA GeForce GTX 1650/PCIe/SSE2", 4, 6, 16, 6, 1920, 1080),
      new Pc("GTX 1650 laptop", "NVIDIA GeForce GTX 1650 with Max-Q Design/PCIe/SSE2", 4, 8, 16, 6, 1920, 1080),
      new Pc("GTX 1660 Super", "NVIDIA GeForce GTX 1660 SUPER/PCIe/SSE2", 6, 12, 16, 8, 1920, 1080),
      new Pc("GTX 1070", "NVIDIA GeForce GTX 1070/PCIe/SSE2", 8, 8, 16, 6, 1920, 1080),
      new Pc("RX 6500 XT", "AMD Radeon RX 6500 XT", 4, 12, 16, 6, 1920, 1080),
      new Pc("RTX 2050 laptop", "NVIDIA GeForce RTX 2050/PCIe/SSE2", 4, 8, 16, 6, 1920, 1080),
      new Pc("RTX 3050 laptop", "NVIDIA GeForce RTX 3050 Laptop GPU/PCIe/SSE2", 4, 16, 16, 8, 1920, 1080),
      new Pc("RTX 3050 desktop", "NVIDIA GeForce RTX 3050/PCIe/SSE2", 8, 12, 16, 8, 1920, 1080),
      new Pc("RTX 2060", "NVIDIA GeForce RTX 2060/PCIe/SSE2", 6, 12, 16, 8, 1920, 1080),
      new Pc("RTX 2070 Super", "NVIDIA GeForce RTX 2070 SUPER/PCIe/SSE2", 8, 12, 16, 8, 1920, 1080),
      new Pc("RTX 2080 Ti", "NVIDIA GeForce RTX 2080 Ti/PCIe/SSE2", 11, 16, 32, 10, 2560, 1440),
      new Pc("RTX 3060 1440p", "NVIDIA GeForce RTX 3060/PCIe/SSE2", 12, 12, 32, 10, 2560, 1440),
      new Pc("RTX 3060 1080p", "NVIDIA GeForce RTX 3060/PCIe/SSE2", 12, 12, 16, 8, 1920, 1080),
      new Pc("RTX 4060 laptop", "NVIDIA GeForce RTX 4060 Laptop GPU/PCIe/SSE2", 8, 16, 16, 8, 2560, 1600),
      new Pc("RTX 4060 desktop", "NVIDIA GeForce RTX 4060/PCIe/SSE2", 8, 12, 32, 8, 1920, 1080),
      new Pc("RX 6600", "AMD Radeon RX 6600", 8, 12, 16, 8, 1920, 1080),
      new Pc("RX 7600 1440p", "AMD Radeon RX 7600", 8, 12, 32, 8, 2560, 1440),
      new Pc("Arc A750", "Intel(R) Arc(TM) A750 Graphics", -1, 12, 16, 8, 1920, 1080),
      new Pc("Arc B580", "Intel(R) Arc(TM) B580 Graphics", -1, 12, 32, 8, 2560, 1440),
      new Pc("RTX 3070 1440p", "NVIDIA GeForce RTX 3070/PCIe/SSE2", 8, 16, 32, 12, 2560, 1440),
      new Pc("RTX 4060 Ti 1440p", "NVIDIA GeForce RTX 4060 Ti/PCIe/SSE2", 8, 12, 32, 10, 2560, 1440),
      new Pc("RX 6700 XT", "AMD Radeon RX 6700 XT", 12, 12, 32, 10, 2560, 1440),
      new Pc("RTX 4070 1440p", "NVIDIA GeForce RTX 4070/PCIe/SSE2", 12, 20, 32, 12, 2560, 1440),
      new Pc("RTX 4070 6GB heap", "NVIDIA GeForce RTX 4070/PCIe/SSE2", 12, 20, 32, 6, 2560, 1440),
      new Pc("RX 7800 XT 1440p", "AMD Radeon RX 7800 XT", 16, 16, 32, 12, 2560, 1440),
      new Pc("RTX 3080 laptop", "NVIDIA GeForce RTX 3080 Laptop GPU/PCIe/SSE2", 16, 16, 32, 10, 2560, 1440),
      new Pc("RTX 4080 Super 1440p", "NVIDIA GeForce RTX 4080 SUPER/PCIe/SSE2", 16, 16, 64, 16, 2560, 1440),
      new Pc("RTX 4090 4K", "NVIDIA GeForce RTX 4090/PCIe/SSE2", 24, 32, 64, 16, 3840, 2160),
      new Pc("RTX 5070 1440p", "NVIDIA GeForce RTX 5070/PCIe/SSE2", 12, 16, 32, 12, 2560, 1440),
      new Pc("RX 9070 XT 1440p", "AMD Radeon RX 9070 XT", 16, 16, 32, 12, 2560, 1440),
      new Pc("Unknown GPU", "Some Future GPU 9000", -1, 12, 16, 8, 1920, 1080),
    };
    System.out.printf("%-21s %-1s %-1s %-1s | %-3s %-3s %-5s %-9s %-5s %-4s | %-3s %-6s %-6s %-2s| %-4s %-4s %-5s %-3s %-7s %-4s %-3s %-4s%n",
        "PC", "g", "c", "r", "rd", "sim", "gfx", "particles", "cloud", "ent", "dh", "dhVert", "leaves", "th", "rain", "wthr", "sound", "emf", "dynLt", "port", "wak", "sky");
    for (Pc p : pcs) {
      boolean mobile = HardwareTiers.isMobileGpu(p.gpu());
      int g = HardwareTiers.effectiveGpuTier(p.gpu());
      int c = HardwareTiers.cpuTier(p.threads()), r = HardwareTiers.ramTier(p.heapGb(), p.sysGb());
      int res = SmartTune.resLevel((long) p.w() * p.h());
      GfxSettings s = SmartTune.build(g, c, r, p.heapGb(), p.vram(), mobile, res);
      System.out.printf("%-21s %d %d %d | %-3d %-3d %-5s %-9s %-5s %-4.2f | %-3d %-6s %-6s %-2d| %-4d %-4.2f %-5s %-3d %-7s %-4s %-3d %-4s%s%n",
          p.label(), g, c, r, s.renderDistance, s.simulationDistance, s.graphics, s.particles, s.clouds, s.entityDistance,
          s.dhRadius, s.dhVertical, s.sodiumDetail, s.dhThreads, s.dhExtras, s.weatherParticles,
          s.soundPhysics ? "" + s.soundRays : "off", s.emfLod, s.dynLights, s.soundBounces, s.wakeParticles,
          s.skyExtras ? "on" : "off", mobile ? "  (laptop)" : "");
    }
  }
}
