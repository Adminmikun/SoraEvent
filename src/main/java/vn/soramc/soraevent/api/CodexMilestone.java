package vn.soramc.soraevent.api;

import java.util.ArrayList;
import java.util.List;

/**
 * Mốc phần thưởng của Sổ Sưu Tập (Event Codex) cho từng mùa.
 */
public final class CodexMilestone {
    private String milestoneId;
    private String title;
    private int requiredPercent;
    private double vaultMoneyReward;
    private String deluxeTagId;
    private List<String> commands = new ArrayList<>();

    public CodexMilestone() {}

    public CodexMilestone(String milestoneId, String title, int requiredPercent, double vaultMoneyReward, String deluxeTagId, List<String> commands) {
        this.milestoneId = milestoneId;
        this.title = title;
        this.requiredPercent = requiredPercent;
        this.vaultMoneyReward = vaultMoneyReward;
        this.deluxeTagId = deluxeTagId;
        this.commands = commands != null ? new ArrayList<>(commands) : new ArrayList<>();
    }

    public String getMilestoneId() { return milestoneId; }
    public String getTitle() { return title; }
    public int getRequiredPercent() { return requiredPercent; }
    public double getVaultMoneyReward() { return vaultMoneyReward; }
    public String getDeluxeTagId() { return deluxeTagId; }
    public List<String> getCommands() { return commands; }
}
