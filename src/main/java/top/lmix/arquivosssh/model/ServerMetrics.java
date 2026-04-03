package top.lmix.arquivosssh.model;

public record ServerMetrics(
        double cpuUsagePercent,
        long memoryUsedMb,
        long memoryTotalMb,
        long diskUsedMb,
        long diskTotalMb
) {

    public double cpuFraction() {
        return clamp(cpuUsagePercent / 100.0);
    }

    public double memoryFraction() {
        if (memoryTotalMb <= 0) {
            return 0.0;
        }
        return clamp((double) memoryUsedMb / (double) memoryTotalMb);
    }

    public double diskFraction() {
        if (diskTotalMb <= 0) {
            return 0.0;
        }
        return clamp((double) diskUsedMb / (double) diskTotalMb);
    }

    private double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
