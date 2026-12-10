package com.medicine.platform.prescription.infrastructure;

/**
 * drug 表的安全属性读模型行（MyBatis 用 setter 填充）。
 */
public class DrugSafetyRow {

    private Long id;
    private String name;
    private java.math.BigDecimal strength;
    private String doseUnit;
    private java.math.BigDecimal maxDailyDose;
    private Integer maxDays;
    private String allergen;
    private String antibioticLevel;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public java.math.BigDecimal getStrength() {
        return strength;
    }

    public void setStrength(java.math.BigDecimal strength) {
        this.strength = strength;
    }

    public String getDoseUnit() {
        return doseUnit;
    }

    public void setDoseUnit(String doseUnit) {
        this.doseUnit = doseUnit;
    }

    public java.math.BigDecimal getMaxDailyDose() {
        return maxDailyDose;
    }

    public void setMaxDailyDose(java.math.BigDecimal maxDailyDose) {
        this.maxDailyDose = maxDailyDose;
    }

    public Integer getMaxDays() {
        return maxDays;
    }

    public void setMaxDays(Integer maxDays) {
        this.maxDays = maxDays;
    }

    public String getAllergen() {
        return allergen;
    }

    public void setAllergen(String allergen) {
        this.allergen = allergen;
    }

    public String getAntibioticLevel() {
        return antibioticLevel;
    }

    public void setAntibioticLevel(String antibioticLevel) {
        this.antibioticLevel = antibioticLevel;
    }
}
