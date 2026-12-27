package vn.soramc.soraevent.api;

import java.util.ArrayList;
import java.util.List;

/**
 * Một mục đổi quà trong Shop Sự Kiện hoặc Kho Hồi Ức.
 */
public final class ShopOffer {
    private String offerId;
    private String seasonId;
    private String rewardItemId;
    private int rewardAmount = 1;
    private String rewardTagId;
    private List<String> rewardCommands = new ArrayList<>();
    private String displayName;
    private String displayMaterial = "CHEST";
    private List<String> description = new ArrayList<>();
    private int pointCost = 0;
    private double vaultMoneyCost = 0.0;
    private int legacyTokenCost = 0;
    private int dailyLimit = 0;
    private int seasonLimit = 0;
    private boolean availableInLegacyVault = false;

    public ShopOffer() {}

    public String getOfferId() { return offerId; }
    public ShopOffer setOfferId(String offerId) { this.offerId = offerId; return this; }

    public String getSeasonId() { return seasonId; }
    public ShopOffer setSeasonId(String seasonId) { this.seasonId = seasonId; return this; }

    public String getRewardItemId() { return rewardItemId; }
    public ShopOffer setRewardItemId(String rewardItemId) { this.rewardItemId = rewardItemId; return this; }

    public int getRewardAmount() { return rewardAmount; }
    public ShopOffer setRewardAmount(int rewardAmount) { this.rewardAmount = rewardAmount; return this; }

    public String getRewardTagId() { return rewardTagId; }
    public ShopOffer setRewardTagId(String rewardTagId) { this.rewardTagId = rewardTagId; return this; }

    public List<String> getRewardCommands() { return rewardCommands; }
    public ShopOffer setRewardCommands(List<String> rewardCommands) { this.rewardCommands = rewardCommands != null ? new ArrayList<>(rewardCommands) : new ArrayList<>(); return this; }

    public String getDisplayName() { return displayName; }
    public ShopOffer setDisplayName(String displayName) { this.displayName = displayName; return this; }

    public String getDisplayMaterial() { return displayMaterial; }
    public ShopOffer setDisplayMaterial(String displayMaterial) { this.displayMaterial = displayMaterial; return this; }

    public List<String> getDescription() { return description; }
    public ShopOffer setDescription(List<String> description) { this.description = description != null ? new ArrayList<>(description) : new ArrayList<>(); return this; }

    public int getPointCost() { return pointCost; }
    public ShopOffer setPointCost(int pointCost) { this.pointCost = pointCost; return this; }

    public double getVaultMoneyCost() { return vaultMoneyCost; }
    public ShopOffer setVaultMoneyCost(double vaultMoneyCost) { this.vaultMoneyCost = vaultMoneyCost; return this; }

    public int getLegacyTokenCost() { return legacyTokenCost; }
    public ShopOffer setLegacyTokenCost(int legacyTokenCost) { this.legacyTokenCost = legacyTokenCost; return this; }

    public int getDailyLimit() { return dailyLimit; }
    public ShopOffer setDailyLimit(int dailyLimit) { this.dailyLimit = dailyLimit; return this; }

    public int getSeasonLimit() { return seasonLimit; }
    public ShopOffer setSeasonLimit(int seasonLimit) { this.seasonLimit = seasonLimit; return this; }

    public boolean isAvailableInLegacyVault() { return availableInLegacyVault; }
    public ShopOffer setAvailableInLegacyVault(boolean availableInLegacyVault) { this.availableInLegacyVault = availableInLegacyVault; return this; }
}
