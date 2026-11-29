ALTER TABLE rates DROP CONSTRAINT uk_rate_name;
ALTER TABLE rates
    ADD CONSTRAINT uk_rate_category_name UNIQUE (category_id, name);

ALTER TABLE guest_documents ADD COLUMN hotel_id BIGINT;
UPDATE guest_documents gd
SET hotel_id = p.hotel_id
FROM profiles p
WHERE gd.profile_id = p.id;

ALTER TABLE guest_documents
    ADD CONSTRAINT fk_guest_documents_hotel
        FOREIGN KEY (hotel_id) REFERENCES hotels (id);
ALTER TABLE guest_documents DROP CONSTRAINT uk_guest_document_type_number;
ALTER TABLE guest_documents
    ADD CONSTRAINT uk_guest_document_hotel_type_number
        UNIQUE (hotel_id, document_type, document_number);
