package db.migration;

import com.sirius.sirius.security.DocumentNumberCrypto;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Map;

public class V12__encrypt_guest_document_numbers extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        long rowCount = countGuestDocuments(connection);
        Map<String, String> environment = System.getenv();
        DocumentNumberCrypto crypto = new DocumentNumberCrypto(
                environment.getOrDefault("APP_DATA_ENCRYPTION_KEY_ID", "v1"),
                environment.get("APP_DATA_ENCRYPTION_KEY_BASE64"),
                environment.get("APP_DATA_ENCRYPTION_PREVIOUS_KEYS"),
                environment.get("APP_DATA_ENCRYPTION_HASH_KEY_BASE64"));
        if (rowCount > 0 && (!crypto.isEncryptionConfigured() || !crypto.isHashingConfigured())) {
            throw new IllegalStateException(
                    "APP_DATA_ENCRYPTION_KEY_BASE64 and APP_DATA_ENCRYPTION_HASH_KEY_BASE64 are required to encrypt existing guest documents");
        }

        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE guest_documents ALTER COLUMN document_number TYPE varchar(512)");
            statement.execute("ALTER TABLE guest_documents ALTER COLUMN record_number TYPE varchar(512)");
            statement.execute("ALTER TABLE guest_documents ADD COLUMN document_number_hash varchar(64)");
        }

        if (rowCount > 0) {
            encryptExistingRows(connection, crypto);
        }

        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE guest_documents ALTER COLUMN document_number_hash SET NOT NULL");
            statement.execute("ALTER TABLE guest_documents DROP CONSTRAINT uk_guest_document_hotel_type_number");
            statement.execute("ALTER TABLE guest_documents ADD CONSTRAINT uk_guest_document_hotel_type_number_hash "
                    + "UNIQUE (hotel_id, document_type, document_number_hash)");
        }
    }

    private long countGuestDocuments(Connection connection) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT count(*) FROM guest_documents")) {
            result.next();
            return result.getLong(1);
        }
    }

    private void encryptExistingRows(Connection connection, DocumentNumberCrypto crypto) throws Exception {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT id, document_number, record_number FROM guest_documents ORDER BY id");
             ResultSet rows = select.executeQuery();
             PreparedStatement update = connection.prepareStatement(
                     "UPDATE guest_documents SET document_number = ?, record_number = ?, document_number_hash = ? WHERE id = ?")) {
            while (rows.next()) {
                String documentNumber = rows.getString("document_number");
                String recordNumber = rows.getString("record_number");
                update.setString(1, crypto.encrypt(documentNumber));
                update.setString(2, crypto.encrypt(recordNumber));
                update.setString(3, crypto.hash(documentNumber));
                update.setLong(4, rows.getLong("id"));
                update.addBatch();
            }
            update.executeBatch();
        }
    }
}
