-- Align the column type with the JPA converter used by DamageAssessment.
ALTER TABLE damage_assessment
    ALTER COLUMN damage_areas TYPE TEXT
    USING damage_areas::TEXT;
