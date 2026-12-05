package com.sni.bokaticowork.core.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Colonne texte chiffree au repos ({@link SensitiveDataCipher}) ; une valeur ancienne en clair reste lisible. */
@Converter
public class EncryptedTextConverter implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String attribute) {
        SensitiveDataCipher cipher = SensitiveDataCipher.current();
        return cipher == null ? attribute : cipher.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        SensitiveDataCipher cipher = SensitiveDataCipher.current();
        return cipher == null ? dbData : cipher.decrypt(dbData);
    }
}
