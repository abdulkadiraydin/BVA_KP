package com.bvakp.automation.model;

/**
 * Veri seti oluşturulurken girilen periyodik güncelleme planı.
 *
 * @param siklik Sıklık alanına girilecek değer (1-12)
 * @param aralik Aralık listesindeki seçenek (ör. "Gün", "Hafta", "Ay", "Yıl")
 */
public record GuncellemePlani(String siklik, String aralik) {}
