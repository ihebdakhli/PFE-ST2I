package tn.st2i.user_backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import tn.st2i.user_backend.dto.UserCreateDTO;
import tn.st2i.user_backend.dto.UserDTO;
import tn.st2i.user_backend.dto.UserDetailsDTO;
import tn.st2i.user_backend.entity.Classe;
import tn.st2i.user_backend.entity.Discipline;
import tn.st2i.user_backend.entity.Etablissement;
import tn.st2i.user_backend.entity.Permission;
import tn.st2i.user_backend.entity.Region;
import tn.st2i.user_backend.entity.Role;
import tn.st2i.user_backend.entity.User;
import tn.st2i.user_backend.repository.ClasseRepository;
import tn.st2i.user_backend.repository.DisciplineRepository;
import tn.st2i.user_backend.repository.EtablissementRepository;
import tn.st2i.user_backend.repository.RegionRepository;
import tn.st2i.user_backend.repository.RoleRepository;
import tn.st2i.user_backend.repository.UserRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private EtablissementRepository etablissementRepository;
    @Mock private ClasseRepository classeRepository;
    @Mock private DisciplineRepository disciplineRepository;
    @Mock private RegionRepository regionRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @InjectMocks private UserService userService;

    private Role teacherRole;

    @BeforeEach
    void setUp() {
        teacherRole = new Role();
        teacherRole.setId(1L);
        teacherRole.setName("TEACHER");
        Permission p = new Permission();
        p.setId(10L);
        p.setName("READ_SCHEDULE");
        teacherRole.setPermissions(Set.of(p));
    }

    @Test
    @DisplayName("loadUserByUsername returns Spring Security user when email exists")
    void loadUserByUsername_ok() {
        User u = new User();
        u.setId(5L);
        u.setEmail("john@domain.tn");
        u.setPassword("ENCODED");
        u.setRole(teacherRole);
        u.setBlocked(false);

        when(userRepository.findByEmail("john@domain.tn")).thenReturn(Optional.of(u));
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);

        UserDetails details = userService.loadUserByUsername("john@domain.tn");

        assertEquals("john@domain.tn", details.getUsername());
        assertEquals("ENCODED", details.getPassword());
        assertTrue(details.isAccountNonLocked());
        assertTrue(details.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("READ_SCHEDULE")));

        verify(userRepository).findByEmail("john@domain.tn");
    }

    @Test
    @DisplayName("loadUserByUsername throws when email not found")
    void loadUserByUsername_notFound() {
        when(userRepository.findByEmail("missing@domain.tn")).thenReturn(Optional.empty());
        assertThrows(UsernameNotFoundException.class, () -> userService.loadUserByUsername("missing@domain.tn"));
    }

    @Test
    @DisplayName("createUser encodes password and persists user with relations")
    void createUser_ok() {
        UserCreateDTO dto = new UserCreateDTO();
        dto.setFirstName("John");
        dto.setLastName("Doe");
        dto.setEmail("john@domain.tn");
        dto.setPassword("12345");
        dto.setAddress("Tunis");
        dto.setBirthDate(LocalDate.of(1990,1,1));
        dto.setGender("HOMME");
        dto.setRoleId(1L);
        dto.setEtablissementId(2L);
        dto.setDisciplineId(3L);
        dto.setRegionId(4L);

        Etablissement etab = new Etablissement(); etab.setId(2L);
        Discipline disc = new Discipline(); disc.setId(3L);
        Region reg = new Region(); reg.setId(4L);

        when(roleRepository.findById(1L)).thenReturn(Optional.of(teacherRole));
        when(etablissementRepository.findById(2L)).thenReturn(Optional.of(etab));
        when(disciplineRepository.findById(3L)).thenReturn(Optional.of(disc));
        when(regionRepository.findById(4L)).thenReturn(Optional.of(reg));
        when(passwordEncoder.encode("12345")).thenReturn("ENC");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDTO result = userService.createUser(dto);

        assertEquals("john@domain.tn", result.getEmail());
        verify(passwordEncoder).encode("12345");
        verify(userRepository).save(any(User.class));
    }

    @Test
    @DisplayName("updateUser throws NOT_FOUND when user missing")
    void updateUser_missing() {
        UserCreateDTO dto = new UserCreateDTO();
        dto.setId(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> userService.updateUser(dto));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    @DisplayName("blockUser sets isBlocked to true and saves")
    void blockUser_ok() {
        User u = new User(); u.setId(1L); u.setBlocked(false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(u));
        when(userRepository.save(any(User.class))).thenReturn(u);

        userService.blockUser(1L);

        assertTrue(u.isBlocked());
        verify(userRepository).save(u);
    }

    @Test
    @DisplayName("unblockUser sets isBlocked to false and saves")
    void unblockUser_ok() {
        User u = new User(); u.setId(1L); u.setBlocked(true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(u));
        when(userRepository.save(any(User.class))).thenReturn(u);

        userService.unblockUser(1L);

        assertFalse(u.isBlocked());
        verify(userRepository).save(u);
    }

    @Test
    @DisplayName("assignRole updates user's role")
    void assignRole_ok() {
        User u = new User(); u.setId(7L);
        when(userRepository.findById(7L)).thenReturn(Optional.of(u));
        when(roleRepository.findById(1L)).thenReturn(Optional.of(teacherRole));
        when(userRepository.save(any(User.class))).thenReturn(u);

        userService.assignRole(7L, 1L);

        assertEquals(teacherRole, u.getRole());
        verify(userRepository).save(u);
    }

    @Test
    @DisplayName("getUserDetailsByUsername returns expected DTO")
    void getUserDetailsByUsername_ok() {
        User u = new User();
        u.setEmail("a@b.c");
        u.setRole(teacherRole);
        u.setBlocked(false);
        when(userRepository.findByEmail("a@b.c")).thenReturn(Optional.of(u));

        UserDetailsDTO dto = userService.getUserDetailsByUsername("a@b.c");

        assertEquals("a@b.c", dto.getUsername());
        assertEquals("a@b.c", dto.getEmail());
        assertTrue(dto.getAuthorities().contains("READ_SCHEDULE"));
        assertTrue(dto.isActive());
    }

    @Test
    @DisplayName("searchUsers delegates to repository and maps to DTO")
    void searchUsers_ok() {
        User u1 = new User(); u1.setEmail("u1@x.tn"); u1.setRole(teacherRole);
        Pageable pageable = PageRequest.of(0, 10);
        Page<User> page = new PageImpl<>(List.of(u1), pageable, 1);
        when(userRepository.findAll(any(), eq(pageable))).thenReturn(page);

        Page<UserDTO> result = userService.searchUsers("u", null, null, null, pageable);

        assertEquals(1, result.getTotalElements());
        assertEquals("u1@x.tn", result.getContent().get(0).getEmail());
        verify(userRepository).findAll(any(), eq(pageable));
    }

    @Test
    @DisplayName("affecterClasse sets class and saves the user")
    void affecterClasse_ok() {
        User u = new User(); u.setId(1L);
        Classe c = new Classe(); c.setId(2L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(u));
        when(classeRepository.findById(2L)).thenReturn(Optional.of(c));
        when(userRepository.save(any(User.class))).thenReturn(u);

        UserDTO dto = userService.affecterClasse(1L, 2L);

        assertEquals(2L, dto.getClasseId());
        verify(userRepository).save(u);
    }

    @Test
    @DisplayName("affecterDiscipline sets discipline and saves the user")
    void affecterDiscipline_ok() {
        User u = new User(); u.setId(1L);
        Discipline d = new Discipline(); d.setId(9L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(u));
        when(disciplineRepository.findById(9L)).thenReturn(Optional.of(d));
        when(userRepository.save(any(User.class))).thenReturn(u);

        UserDTO dto = userService.affecterDiscipline(1L, 9L);

        assertEquals(9L, dto.getDisciplineId());
        verify(userRepository).save(u);
    }
}
