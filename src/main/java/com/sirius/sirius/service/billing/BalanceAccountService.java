package com.sirius.sirius.service.billing;

import com.sirius.sirius.dto.BalanceAccountResponse;
import com.sirius.sirius.dto.BalanceTransactionResponse;
import com.sirius.sirius.exception.ConflictException;
import com.sirius.sirius.exception.NotFoundException;
import com.sirius.sirius.exception.ValidationException;
import com.sirius.sirius.mappers.BalanceAccountMapper;
import com.sirius.sirius.mappers.BalanceTransactionMapper;
import com.sirius.sirius.security.CurrentUser;
import com.sirius.sirius.store.entity.billing.BalanceAccountEntity;
import com.sirius.sirius.store.entity.billing.BalanceTransactionEntity;
import com.sirius.sirius.store.entity.billing.FolioEntity;
import com.sirius.sirius.store.entity.billing.PaymentEntity;
import com.sirius.sirius.store.entity.hotel.HotelEntity;
import com.sirius.sirius.store.entity.reservation.ProfileEntity;
import com.sirius.sirius.store.enums.BalanceAccountStatus;
import com.sirius.sirius.store.enums.BalanceTransactionType;
import com.sirius.sirius.store.enums.FolioStatus;
import com.sirius.sirius.store.enums.PaymentMethod;
import com.sirius.sirius.store.repository.BalanceAccountRepository;
import com.sirius.sirius.store.repository.BalanceTransactionRepository;
import com.sirius.sirius.store.repository.FolioRepository;
import com.sirius.sirius.store.repository.HotelRepository;
import com.sirius.sirius.store.repository.PaymentRepository;
import com.sirius.sirius.store.repository.ProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BalanceAccountService {
    private LedgerService ledger;
    @Autowired(required = false) public void setLedger(LedgerService ledger) { this.ledger = ledger; }

    private final BalanceAccountRepository balanceAccountRepository;
    private final BalanceTransactionRepository balanceTransactionRepository;
    private final ProfileRepository profileRepository;
    private final HotelRepository hotelRepository;
    private final FolioRepository folioRepository;
    private final PaymentRepository paymentRepository;
    private final CashRegisterService cashRegisterService;

    private final BalanceAccountMapper balanceAccountMapper;
    private final BalanceTransactionMapper balanceTransactionMapper;

    private final Clock clock;
    private final CurrentUser currentUser;

    @Transactional(readOnly = true)
    public BalanceAccountResponse getByProfileAndHotel(
            Long profileId,
            Long hotelId
    ) {
        validateProfileExists(profileId);
        findHotel(hotelId);

        BalanceAccountEntity account = findActiveAccount(profileId, hotelId)
                .orElseThrow(() -> new NotFoundException(
                        "Balance account not found for profile "
                                + profileId + " and hotel " + hotelId
                ));

        return balanceAccountMapper.toResponse(account);
    }

    @Transactional(readOnly = true)
    public List<BalanceAccountResponse> getAllByProfileAndHotel(
            Long profileId,
            Long hotelId
    ) {
        validateProfileExists(profileId);
        findHotel(hotelId);

        return balanceAccountRepository
                .findAllByCustomerIdAndHotelIdOrderByCreatedAtDesc(
                        profileId,
                        hotelId
                )
                .stream()
                .map(balanceAccountMapper::toResponse)
                .toList();
    }

    @Transactional
    public BalanceAccountResponse getOrCreate(
            Long profileId,
            Long hotelId
    ) {
        return getOrCreateResult(profileId, hotelId).account();
    }

    @Transactional
    public GetOrCreateResult getOrCreateResult(Long profileId, Long hotelId) {
        ProfileEntity profile = profileRepository
                .findByIdForUpdate(profileId)
                .orElseThrow(() -> new NotFoundException(
                        "Profile not found with id: " + profileId
                ));

        HotelEntity hotel = findHotel(hotelId);
        validateProfileHotel(profile, hotelId);

        var activeAccount = findActiveAccountForUpdate(profileId, hotelId);
        boolean created = activeAccount.isEmpty();
        BalanceAccountEntity account = activeAccount.orElseGet(() -> createAccount(profile, hotel));
        return new GetOrCreateResult(balanceAccountMapper.toResponse(account), created);
    }

    @Transactional
    public BalanceAccountResponse createNew(
            Long profileId,
            Long hotelId
    ) {
        ProfileEntity profile = profileRepository
                .findByIdForUpdate(profileId)
                .orElseThrow(() -> new NotFoundException(
                        "Profile not found with id: " + profileId
                ));

        HotelEntity hotel = findHotel(hotelId);
        validateProfileHotel(profile, hotelId);
        if (findActiveAccountForUpdate(profileId, hotelId).isPresent()) {
            throw new ConflictException("Active balance account already exists");
        }
        BalanceAccountEntity account = createAccount(profile, hotel);
        return balanceAccountMapper.toResponse(account);
    }

    @Transactional
    public BalanceAccountResponse deposit(
            Long profileId,
            Long hotelId,
            BigDecimal amount,
            String description,
            String idempotencyKey,
            PaymentMethod paymentMethod,
            Long legalEntityId
    ) {
        validateAmount(amount);
        validateManualOperation(description, idempotencyKey);
        validateDepositMethod(paymentMethod);
        validateLegalEntityId(legalEntityId);

        ProfileEntity profile = profileRepository
                .findByIdForUpdate(profileId)
                .orElseThrow(() -> new NotFoundException(
                        "Profile not found with id: " + profileId
                ));

        HotelEntity hotel = findHotel(hotelId);
        validateProfileHotel(profile, hotelId);

        BalanceAccountEntity account = findActiveAccountForUpdate(profileId, hotelId)
                .orElseGet(() -> createAccount(profile, hotel));

        BalanceTransactionEntity repeated = findRepeatedTransaction(idempotencyKey,
                account, BalanceTransactionType.DEPOSIT, amount, description);
        if (repeated != null) return balanceAccountMapper.toResponse(account);

        validateActive(account);
        validateCreditCapacity(account, amount);

        account.setBalance(account.getBalance().add(amount));

        balanceAccountRepository.save(account);

        cashRegisterService.recordBalanceDeposit(hotelId, legalEntityId, paymentMethod, amount, description);
        createTransaction(
                account,
                BalanceTransactionType.DEPOSIT,
                amount,
                description,
                null,
                idempotencyKey
        );

        return balanceAccountMapper.toResponse(account);
    }

    @Transactional
    public BalanceAccountResponse deposit(
            Long accountId,
            BigDecimal amount,
            String description,
            String idempotencyKey,
            PaymentMethod paymentMethod,
            Long legalEntityId
    ) {
        validateAmount(amount);
        validateManualOperation(description, idempotencyKey);
        validateDepositMethod(paymentMethod);
        validateLegalEntityId(legalEntityId);

        BalanceAccountEntity account = getAccountForUpdate(accountId);
        BalanceTransactionEntity repeated = findRepeatedTransaction(idempotencyKey,
                account, BalanceTransactionType.DEPOSIT, amount, description);
        if (repeated != null) return balanceAccountMapper.toResponse(account);
        validateActive(account);
        validateCreditCapacity(account, amount);
        account.setBalance(account.getBalance().add(amount));
        balanceAccountRepository.save(account);
        cashRegisterService.recordBalanceDeposit(account.getHotel().getId(), legalEntityId,
                paymentMethod, amount, description);

        createTransaction(
                account,
                BalanceTransactionType.DEPOSIT,
                amount,
                description,
                null,
                idempotencyKey
        );

        return balanceAccountMapper.toResponse(account);
    }

    @Transactional
    public BalanceAccountResponse close(Long accountId) {
        BalanceAccountEntity account = getAccountForUpdate(accountId);

        if (account.getBalance().compareTo(BigDecimal.ZERO) != 0) {
            throw new ConflictException(
                    "Return or spend the remaining balance before closing the account"
            );
        }

        account.setStatus(BalanceAccountStatus.CLOSED);
        return balanceAccountMapper.toResponse(
                balanceAccountRepository.save(account)
        );
    }

    @Transactional
    public BalanceAccountResponse refund(
            Long accountId,
            BigDecimal amount,
            String description,
            String idempotencyKey
    ) {
        validateAmount(amount);
        validateManualOperation(description, idempotencyKey);

        BalanceAccountEntity account = getAccountForUpdate(accountId);
        BalanceTransactionEntity repeated = findRepeatedTransaction(idempotencyKey,
                account, BalanceTransactionType.REFUND, amount, description);
        if (repeated != null) return balanceAccountMapper.toResponse(account);
        validateActive(account);
        validateCreditCapacity(account, amount);

        account.setBalance(account.getBalance().add(amount));

        balanceAccountRepository.save(account);

        createTransaction(
                account,
                BalanceTransactionType.REFUND,
                amount,
                description,
                null,
                idempotencyKey
        );

        return balanceAccountMapper.toResponse(account);
    }

    @Transactional
    public BalanceAccountResponse debit(
            Long accountId,
            BigDecimal amount,
            String description,
            String idempotencyKey
    ) {
        validateAmount(amount);
        validateManualOperation(description, idempotencyKey);

        BalanceAccountEntity account = getAccountForUpdate(accountId);
        BalanceTransactionEntity repeated = findRepeatedTransaction(idempotencyKey,
                account, BalanceTransactionType.ADJUSTMENT_DEBIT, amount, description);
        if (repeated != null) return balanceAccountMapper.toResponse(account);

        validateActive(account);
        validateSufficientBalance(account, amount);

        account.setBalance(account.getBalance().subtract(amount));

        balanceAccountRepository.save(account);

        createTransaction(
                account,
                BalanceTransactionType.ADJUSTMENT_DEBIT,
                amount,
                description,
                null,
                idempotencyKey
        );

        return balanceAccountMapper.toResponse(account);
    }

    @Transactional
    public BalanceAccountResponse payFolio(
            Long accountId,
            Long folioId,
            BigDecimal amount,
            String description,
            String idempotencyKey
    ) {
        validateAmount(amount);
        validateIdempotencyKey(idempotencyKey);

        FolioEntity folio = folioRepository.findByIdForUpdate(folioId)
                .orElseThrow(() -> new NotFoundException(
                        "Folio not found with id: " + folioId
                ));

        PaymentEntity repeatedPayment = findRepeatedBalancePayment(idempotencyKey, folio, amount, description);
        if (repeatedPayment != null) {
            if (repeatedPayment.getBalanceAccount() == null) {
                throw new ConflictException("Repeated balance payment has no linked account");
            }
            BalanceAccountEntity repeatedAccount = getAccountForUpdate(repeatedPayment.getBalanceAccount().getId());
            if (!repeatedAccount.getId().equals(accountId)
                    || folio.getPayer() == null
                    || repeatedPayment.getPayer() == null
                    || !repeatedPayment.getPayer().getId().equals(repeatedAccount.getCustomer().getId())
                    || !repeatedAccount.getHotel().getId().equals(folio.getHotel().getId())) {
                throw new ConflictException("Idempotency key was already used for another balance account");
            }
            return balanceAccountMapper.toResponse(repeatedAccount);
        }

        BalanceAccountEntity account = getAccountForUpdate(accountId);

        validateActive(account);
        validateOpenFolio(folio);
        validateSameHotel(account, folio);
        validateFolioPayer(account, folio);
        validateSufficientBalance(account, amount);
        validateFolioBalance(folio, amount);

        account.setBalance(account.getBalance().subtract(amount));

        PaymentEntity payment = PaymentEntity.builder()
                .folio(folio)
                .method(PaymentMethod.BALANCE)
                .balanceAccount(account)
                .payer(folio.getPayer())
                .idempotencyKey(idempotencyKey)
                .performedBy(currentUser.getOrNull())
                .amount(amount)
                .description(description)
                .paidAt(LocalDateTime.now(clock))
                .build();

        PaymentEntity savedPayment = paymentRepository.save(payment);
        if (ledger != null) ledger.postPayment(savedPayment);

        folio.addPayment(savedPayment);

        balanceAccountRepository.save(account);
        folioRepository.save(folio);

        createTransaction(
                account,
                BalanceTransactionType.FOLIO_PAYMENT,
                amount,
                description,
                folio,
                savedPayment
        );

        return balanceAccountMapper.toResponse(account);
    }

    @Transactional
    public List<BalanceAccountResponse> payFolioFromProfileBalance(
            Long profileId,
            Long hotelId,
            Long folioId,
            BigDecimal amount,
            String description,
            String idempotencyKey
    ) {
        validateAmount(amount);
        validateIdempotencyKey(idempotencyKey);

        FolioEntity folio = folioRepository.findByIdForUpdate(folioId)
                .orElseThrow(() -> new NotFoundException(
                        "Folio not found with id: " + folioId
                ));

        PaymentEntity repeatedPayment = findRepeatedBalancePayment(idempotencyKey, folio, amount, description);
        if (repeatedPayment != null) {
            if (folio.getPayer() == null
                    || repeatedPayment.getPayer() == null
                    || !repeatedPayment.getPayer().getId().equals(profileId)
                    || !folio.getHotel().getId().equals(hotelId)) {
                throw new ConflictException("Idempotency key does not match the folio payer or hotel");
            }
            if (repeatedPayment.getBalanceAccount() == null) {
                throw new ConflictException("Repeated balance payment has no linked account");
            }
            BalanceAccountEntity repeatedAccount = getAccountForUpdate(repeatedPayment.getBalanceAccount().getId());
            if (!repeatedAccount.getCustomer().getId().equals(profileId)
                    || !repeatedAccount.getHotel().getId().equals(hotelId)) {
                throw new ConflictException("Idempotency key was already used for another payer or hotel");
            }
            return List.of(balanceAccountMapper.toResponse(repeatedAccount));
        }
        validateOpenFolio(folio);

        if (folio.getPayer() == null
                || !folio.getPayer().getId().equals(profileId)) {
            throw new ConflictException(
                    "Balance account does not belong to the folio payer"
            );
        }
        if (!folio.getHotel().getId().equals(hotelId)) {
            throw new ValidationException(
                    "Balance account and folio belong to different hotels"
            );
        }

        ProfileEntity profile = profileRepository.findByIdForUpdate(profileId)
                .orElseThrow(() -> new NotFoundException("Profile not found with id: " + profileId));
        if (!profile.getId().equals(folio.getPayer().getId())) {
            throw new ConflictException("Balance account does not belong to the folio payer");
        }
        BalanceAccountEntity account = findActiveAccountForUpdate(profileId, hotelId)
                .orElseThrow(() -> new ConflictException("No active balance account found"));
        validateActive(account);
        validateSufficientBalance(account, amount);
        validateFolioBalance(folio, amount);

        account.setBalance(account.getBalance().subtract(amount));
        PaymentEntity payment = PaymentEntity.builder()
                .folio(folio).method(PaymentMethod.BALANCE).balanceAccount(account)
                .payer(folio.getPayer()).idempotencyKey(idempotencyKey)
                .performedBy(currentUser.getOrNull())
                .amount(amount).description(description).paidAt(LocalDateTime.now(clock)).build();
        PaymentEntity savedPayment = paymentRepository.save(payment);
        if (ledger != null) ledger.postPayment(savedPayment);
        folio.addPayment(savedPayment);
        balanceAccountRepository.save(account);
        folioRepository.save(folio);
        createTransaction(account, BalanceTransactionType.FOLIO_PAYMENT, amount, description, folio, savedPayment);
        return List.of(balanceAccountMapper.toResponse(account));
    }

    @Transactional(readOnly = true)
    public List<BalanceTransactionResponse> getTransactions(
            Long accountId
    ) {
        if (!balanceAccountRepository.existsById(accountId)) {
            throw new NotFoundException(
                    "Balance account not found with id: " + accountId
            );
        }

        return balanceTransactionRepository
                .findAllByBalanceAccountIdOrderByCreatedAtDesc(accountId)
                .stream()
                .map(balanceTransactionMapper::toResponse)
                .toList();
    }

    private BalanceAccountEntity createAccount(
            ProfileEntity profile,
            HotelEntity hotel
    ) {
        BalanceAccountEntity account = new BalanceAccountEntity();

        account.setCustomer(profile);
        account.setHotel(hotel);
        account.setBalance(BigDecimal.ZERO);
        account.setCurrency("UAH");
        account.setStatus(BalanceAccountStatus.ACTIVE);

        return balanceAccountRepository.save(account);
    }

    private java.util.Optional<BalanceAccountEntity> findActiveAccount(Long profileId, Long hotelId) {
        List<BalanceAccountEntity> active = balanceAccountRepository
                .findAllByCustomerIdAndHotelIdAndStatusOrderByCreatedAtDescIdDesc(
                        profileId, hotelId, BalanceAccountStatus.ACTIVE);
        ensureAtMostOneActiveAccount(active);
        return active.stream().findFirst();
    }

    private java.util.Optional<BalanceAccountEntity> findActiveAccountForUpdate(Long profileId, Long hotelId) {
        List<BalanceAccountEntity> active = balanceAccountRepository.findAllByProfileIdAndHotelIdForUpdate(profileId, hotelId).stream()
                .filter(account -> account.getStatus() == BalanceAccountStatus.ACTIVE)
                .toList();
        ensureAtMostOneActiveAccount(active);
        return active.stream().findFirst();
    }

    private void ensureAtMostOneActiveAccount(List<BalanceAccountEntity> activeAccounts) {
        if (activeAccounts.size() > 1) {
            throw new ConflictException(
                    "Multiple active balance accounts exist for this profile and hotel; manual reconciliation is required"
            );
        }
    }

    private void validateCreditCapacity(BalanceAccountEntity account, BigDecimal amount) {
        if (account.getBalance().add(amount).compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw new ValidationException("Balance exceeds the maximum supported amount");
        }
    }

    private ProfileEntity findProfile(Long profileId) {
        return profileRepository.findById(profileId)
                .orElseThrow(() -> new NotFoundException(
                        "Profile not found with id: " + profileId
                ));
    }

    private void validateProfileExists(Long profileId) {
        if (!profileRepository.existsById(profileId)) {
            throw new NotFoundException(
                    "Profile not found with id: " + profileId
            );
        }
    }

    private HotelEntity findHotel(Long hotelId) {
        return hotelRepository.findById(hotelId)
                .orElseThrow(() -> new NotFoundException(
                        "Hotel not found with id: " + hotelId
                ));
    }

    private void validateProfileHotel(ProfileEntity profile, Long hotelId) {
        if (profile.getHotel() == null
                || profile.getHotel().getId() == null
                || !profile.getHotel().getId().equals(hotelId)) {
            throw new ValidationException("Profile does not belong to the requested hotel");
        }
    }

    private BalanceAccountEntity getAccountForUpdate(Long accountId) {
        return balanceAccountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new NotFoundException(
                        "Balance account not found with id: " + accountId
                ));
    }

    private void createTransaction(
            BalanceAccountEntity account,
            BalanceTransactionType type,
            BigDecimal amount,
            String description,
            FolioEntity folio
    ) {
        createTransaction(account, type, amount, description, folio, (PaymentEntity) null);
    }

    private void createTransaction(
            BalanceAccountEntity account,
            BalanceTransactionType type,
            BigDecimal amount,
            String description,
            FolioEntity folio,
            PaymentEntity payment
    ) {
        createTransaction(account, type, amount, description, folio, payment, null);
    }

    private void createTransaction(
            BalanceAccountEntity account,
            BalanceTransactionType type,
            BigDecimal amount,
            String description,
            FolioEntity folio,
            String idempotencyKey
    ) {
        createTransaction(account, type, amount, description, folio, null, idempotencyKey);
    }

    private void createTransaction(
            BalanceAccountEntity account,
            BalanceTransactionType type,
            BigDecimal amount,
            String description,
            FolioEntity folio,
            PaymentEntity payment,
            String idempotencyKey
    ) {
        BalanceTransactionEntity transaction =
                new BalanceTransactionEntity();

        transaction.setBalanceAccount(account);
        transaction.setType(type);
        transaction.setAmount(amount);
        transaction.setBalanceAfter(account.getBalance());
        transaction.setDescription(description);
        transaction.setCreatedAt(LocalDateTime.now(clock));
        transaction.setPayment(payment);
        transaction.setIdempotencyKey(idempotencyKey);
        transaction.setPerformedBy(currentUser.getOrNull());

        if (folio != null) {
            transaction.setFolio(folio);
            transaction.setReservation(folio.getReservation());
        }

        balanceTransactionRepository.save(transaction);
    }

    private BalanceTransactionEntity findRepeatedTransaction(
            String idempotencyKey,
            BalanceAccountEntity account,
            BalanceTransactionType type,
            BigDecimal amount,
            String description
    ) {
        BalanceTransactionEntity existing = balanceTransactionRepository
                .findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing == null) return null;
        if (!existing.getBalanceAccount().getId().equals(account.getId())
                || existing.getType() != type
                || existing.getAmount().compareTo(amount) != 0
                || !java.util.Objects.equals(existing.getDescription(), description)) {
            throw new ConflictException("Idempotency key was already used for a different balance transaction");
        }
        return existing;
    }

    private void validateManualOperation(String description, String idempotencyKey) {
        if (description == null || description.isBlank()) {
            throw new ValidationException("Description is required");
        }
        validateIdempotencyKey(idempotencyKey);
    }

    private void validateDepositMethod(PaymentMethod paymentMethod) {
        if (paymentMethod == null || paymentMethod == PaymentMethod.BALANCE) {
            throw new ValidationException("Deposit payment method must be CASH, CARD or BANK_TRANSFER");
        }
    }

    private void validateLegalEntityId(Long legalEntityId) {
        if (legalEntityId == null) throw new ValidationException("Legal entity is required for a deposit");
    }

    private PaymentEntity findRepeatedBalancePayment(
            String idempotencyKey,
            FolioEntity folio,
            BigDecimal amount,
            String description
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) return null;
        PaymentEntity existing = paymentRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing == null) return null;
        if (existing.getFolio() == null
                || !existing.getFolio().getId().equals(folio.getId())
                || existing.getMethod() != PaymentMethod.BALANCE
                || existing.getAmount().compareTo(amount) != 0
                || !java.util.Objects.equals(existing.getDescription(), description)) {
            throw new ConflictException("Idempotency key was already used for a different payment");
        }
        return existing;
    }

    private void validateIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ValidationException("Idempotency key is required for balance payments");
        }
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ValidationException(
                    "Amount must be greater than zero"
            );
        }

        if (amount.stripTrailingZeros().scale() > 2) {
            throw new ValidationException(
                    "Amount cannot have more than 2 decimal places"
            );
        }
        if (amount.compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw new ValidationException("Amount exceeds the maximum supported amount");
        }
    }

    private void validateActive(BalanceAccountEntity account) {
        if (account.getStatus() != BalanceAccountStatus.ACTIVE) {
            throw new ConflictException(
                    "Balance account is not active"
            );
        }
    }

    private void validateOpenFolio(FolioEntity folio) {
        if (folio.getStatus() != FolioStatus.OPEN) {
            throw new ConflictException(
                    "Cannot pay a closed folio"
            );
        }
    }

    private void validateSameHotel(
            BalanceAccountEntity account,
            FolioEntity folio
    ) {
        if (!account.getHotel().getId().equals(folio.getHotel().getId())) {
            throw new ValidationException(
                    "Balance account and folio belong to different hotels"
            );
        }
    }

    private void validateFolioPayer(
            BalanceAccountEntity account,
            FolioEntity folio
    ) {
        if (folio.getPayer() == null) {
            throw new ValidationException(
                    "Folio payer is not specified"
            );
        }

        if (!folio.getPayer().getId()
                .equals(account.getCustomer().getId())) {
            throw new ConflictException(
                    "Balance account does not belong to the folio payer"
            );
        }
    }

    private void validateSufficientBalance(
            BalanceAccountEntity account,
            BigDecimal amount
    ) {
        if (account.getBalance().compareTo(amount) < 0) {
            throw new ConflictException(
                    "Insufficient balance"
            );
        }
    }

    private void validateFolioBalance(
            FolioEntity folio,
            BigDecimal amount
    ) {
        BigDecimal balance = folio.getBalance();

        if (balance.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ConflictException(
                    "Folio has no outstanding balance"
            );
        }

        if (amount.compareTo(balance) > 0) {
            throw new ConflictException(
                    "Payment amount exceeds the outstanding folio balance"
            );
        }
    }

    public record GetOrCreateResult(BalanceAccountResponse account, boolean created) {}
}
