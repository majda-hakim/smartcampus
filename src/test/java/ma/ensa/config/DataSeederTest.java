package ma.ensa.config;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import ma.ensa.entity.Booking;
import ma.ensa.entity.Facility;
import ma.ensa.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DataSeederTest {

    @Mock
    private EntityManager entityManager;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private ObjectProvider<PasswordEncoder> passwordEncoderProvider;

    @Mock
    private TypedQuery<Long> userCountQuery;

    @Mock
    private TypedQuery<Long> facilityCountQuery;

    @Mock
    private TypedQuery<Long> bookingCountQuery;

    private DataSeeder dataSeeder;

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(passwordEncoderProvider.getIfAvailable(any())).thenReturn(new BCryptPasswordEncoder());
        dataSeeder = new DataSeeder(entityManager, transactionManager, passwordEncoderProvider);
    }

    @Test
    void seedPopulatesUsersFacilitiesAndBookingsWhenDatabaseIsEmpty() {
        when(entityManager.createQuery("SELECT COUNT(u) FROM User u", Long.class)).thenReturn(userCountQuery);
        when(entityManager.createQuery("SELECT COUNT(f) FROM Facility f", Long.class)).thenReturn(facilityCountQuery);
        when(entityManager.createQuery("SELECT COUNT(b) FROM Booking b", Long.class)).thenReturn(bookingCountQuery);

        when(userCountQuery.getSingleResult()).thenReturn(0L);
        when(facilityCountQuery.getSingleResult()).thenReturn(0L);
        when(bookingCountQuery.getSingleResult()).thenReturn(0L);

        List<Object> persisted = new ArrayList<>();
        doAnswer(invocation -> {
            persisted.add(invocation.getArgument(0));
            return null;
        }).when(entityManager).persist(any());

        dataSeeder.run();

        List<User> users = persisted.stream()
                .filter(User.class::isInstance)
                .map(User.class::cast)
                .toList();
        List<Facility> facilities = persisted.stream()
                .filter(Facility.class::isInstance)
                .map(Facility.class::cast)
                .toList();
        List<Booking> bookings = persisted.stream()
                .filter(Booking.class::isInstance)
                .map(Booking.class::cast)
                .toList();

        assertThat(users).hasSize(5);
        assertThat(users).anyMatch(u -> u.getRole() == User.Role.ADMIN && "admin@usms.ac.ma".equals(u.getEmail()));
        assertThat(users).allMatch(u -> u.getPassword() != null && u.getPassword().startsWith("$2"));

        assertThat(facilities).hasSize(7);
        assertThat(facilities).anyMatch(Facility::isActive);
        assertThat(facilities).anyMatch(f -> !f.isActive());

        assertThat(bookings).hasSize(8);
        assertThat(bookings).extracting(Booking::getStatus).contains(
                Booking.Status.PENDING,
                Booking.Status.CONFIRMED,
                Booking.Status.REJECTED,
                Booking.Status.CANCELLED
        );
        assertThat(bookings).allSatisfy(b -> {
            assertThat(b.getStartTime()).isBefore(b.getEndTime());
            assertThat(b.getAttendees()).isLessThanOrEqualTo(b.getFacility().getCapacity());
            assertThat(b.getUser()).isNotNull();
        });
    }

    @Test
    void seedIsIdempotentWhenDataAlreadyExists() {
        when(entityManager.createQuery("SELECT COUNT(u) FROM User u", Long.class)).thenReturn(userCountQuery);
        when(entityManager.createQuery("SELECT COUNT(f) FROM Facility f", Long.class)).thenReturn(facilityCountQuery);
        when(entityManager.createQuery("SELECT COUNT(b) FROM Booking b", Long.class)).thenReturn(bookingCountQuery);

        when(userCountQuery.getSingleResult()).thenReturn(5L);
        when(facilityCountQuery.getSingleResult()).thenReturn(7L);
        when(bookingCountQuery.getSingleResult()).thenReturn(8L);

        dataSeeder.run();

        verify(entityManager, never()).persist(any());
        verify(entityManager, never()).flush();
    }

    @Test
    @SuppressWarnings("unchecked")
    void seedCreatesBookingsWhenUsersAndFacilitiesAlreadyExist() {
        when(entityManager.createQuery("SELECT COUNT(u) FROM User u", Long.class)).thenReturn(userCountQuery);
        when(entityManager.createQuery("SELECT COUNT(f) FROM Facility f", Long.class)).thenReturn(facilityCountQuery);
        when(entityManager.createQuery("SELECT COUNT(b) FROM Booking b", Long.class)).thenReturn(bookingCountQuery);

        when(userCountQuery.getSingleResult()).thenReturn(2L);
        when(facilityCountQuery.getSingleResult()).thenReturn(5L);
        when(bookingCountQuery.getSingleResult()).thenReturn(0L);

        TypedQuery<User> usersQuery = mock(TypedQuery.class);
        TypedQuery<Facility> facilitiesQuery = mock(TypedQuery.class);

        when(entityManager.createQuery(eq("SELECT u FROM User u ORDER BY u.id"), eq(User.class)))
                .thenReturn(usersQuery);
        when(entityManager.createQuery(eq("SELECT f FROM Facility f ORDER BY f.id"), eq(Facility.class)))
                .thenReturn(facilitiesQuery);

        User admin = User.builder().name("Admin").email("admin@usms.ac.ma").password("x").role(User.Role.ADMIN).isActive(true).build();
        User student = User.builder().name("Student").email("etu@usms.ac.ma").password("x").role(User.Role.STUDENT).isActive(true).build();
        when(usersQuery.getResultList()).thenReturn(List.of(admin, student));

        List<Facility> existingFacilities = List.of(
                Facility.builder().name("Amphi").location("A").capacity(200).requiresApproval(true).isActive(true).build(),
                Facility.builder().name("Conf").location("B").capacity(60).requiresApproval(true).isActive(true).build(),
                Facility.builder().name("Lab1").location("C").capacity(40).requiresApproval(true).isActive(true).build(),
                Facility.builder().name("Lab2").location("D").capacity(30).requiresApproval(false).isActive(true).build(),
                Facility.builder().name("S1").location("E").capacity(20).requiresApproval(false).isActive(true).build()
        );
        when(facilitiesQuery.getResultList()).thenReturn(existingFacilities);

        dataSeeder.run();

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(entityManager, times(8)).persist(captor.capture());
        assertThat(captor.getAllValues()).allMatch(Booking.class::isInstance);
    }
}
