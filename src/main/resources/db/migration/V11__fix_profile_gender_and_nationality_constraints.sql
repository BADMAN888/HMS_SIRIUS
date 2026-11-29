UPDATE profiles
SET gender = NULL
WHERE gender = 'HELICOPTER';

ALTER TABLE profiles
    DROP CONSTRAINT IF EXISTS profiles_gender_check;

ALTER TABLE profiles
    ADD CONSTRAINT profiles_gender_check
        CHECK (gender IN ('MALE', 'FEMALE'));

ALTER TABLE profiles
    DROP CONSTRAINT IF EXISTS profiles_nationality_check;
