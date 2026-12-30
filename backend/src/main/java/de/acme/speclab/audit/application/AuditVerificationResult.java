package de.acme.speclab.audit.application;

public record AuditVerificationResult(
        boolean valid,
        long totalEntries,
        Long firstCorruptedSeq,
        String headHash,
        String message
) {
    public static AuditVerificationResult success(long totalEntries, String headHash) {
        return new AuditVerificationResult(true, totalEntries, null, headHash, "Die Hash-Kette ist integer und unverändert.");
    }

    public static AuditVerificationResult corrupted(long totalEntries, long corruptedSeq, String reason) {
        return new AuditVerificationResult(false, totalEntries, corruptedSeq, null, reason);
    }
}
