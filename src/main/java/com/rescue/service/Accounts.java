package com.rescue.service;

import com.rescue.common.Input;
import com.rescue.common.Page;
import com.rescue.common.Problem;
import com.rescue.dto.Requests;
import com.rescue.entity.Rows;
import com.rescue.mapper.SystemMapper;
import com.rescue.security.SessionFilter;
import com.rescue.vo.Views;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Accounts {
    private final SystemMapper mapper;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final String dummyHash;

    public Accounts(SystemMapper mapper, PasswordEncoder encoder, AuditService audit) {
        this.mapper = mapper;
        this.encoder = encoder;
        this.audit = audit;
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional
    public Views.Account register(Requests.Register req, Long actor) {
        long id = create(req, actor);
        audit.success(actor == null ? id : actor, "SYSTEM", actor == null ? "REGISTER" : "CREATE_USER", "USER", id);
        return account(id, actor != null);
    }

    private long create(Requests.Register req, Long actor) {
        String username = Input.username(req.username());
        String nickname = Input.text(req.nickname(), 50, "昵称");
        String hash = encoder.encode(Input.password(req.password()));
        try {
            mapper.insertUser(username, nickname, hash);
        } catch (DuplicateKeyException duplicate) {
            throw Problem.conflict("用户名已存在");
        }
        long id = mapper.lastId();
        for (String code : new String[]{"ADOPTER","DONOR"}) {
            Rows.Role role = mapper.findRole(code);
            if (role == null || role.status() != 1) throw Problem.conflict("基础角色配置缺失或停用");
            mapper.addRole(id,role.id(),actor);
        }
        return id;
    }

    @Transactional
    public void firstAdministrator(Requests.Register req) {
        Rows.Role administrator = lockAdminRole();
        if (mapper.assignedAdminCount() != 0) throw Problem.conflict("管理员已初始化");
        long id = create(req, null);
        mapper.addRole(id,administrator.id(),null);
        audit.success(id,"SYSTEM","BOOTSTRAP_ADMIN","USER",id);
    }

    @Transactional
    public SessionFilter.Credential login(Requests.Login req) {
        Rows.User user = mapper.findByUsername(Input.username(req.username()));
        if (req.password().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new Problem(HttpStatus.UNAUTHORIZED, "LOGIN_FAILED", "用户名、密码或账号状态不正确");
        }
        boolean matches = encoder.matches(req.password(), user == null ? dummyHash : user.passwordHash());
        if (user == null || !matches || user.status() != 1) {
            throw new Problem(HttpStatus.UNAUTHORIZED, "LOGIN_FAILED", "用户名、密码或账号状态不正确");
        }
        mapper.recordLogin(user.id());
        audit.success(user.id(),"SYSTEM","LOGIN","USER",user.id());
        return new SessionFilter.Credential(user.id(), user.sessionVersion());
    }

    @Transactional(readOnly = true)
    public Views.Account account(long id, boolean masked) {
        Rows.User user = mapper.findUser(id);
        if (user == null) throw Problem.missing("账号不存在");
        return view(user, masked);
    }

    @Transactional(readOnly = true)
    public Page<Views.Account> list(String search, Integer status, Page.Request page) {
        String q = Input.search(search);
        if (status != null) Input.status(status);
        return new Page<>(mapper.userList(q,status,page.offset(),page.size()).stream()
                .map(user -> view(user, true)).toList(), mapper.userCount(q,status),page.page(),page.size());
    }

    @Transactional
    public Views.Account update(long id, Requests.Profile req) {
        requireUser(mapper.lockUser(id));
        mapper.updateProfile(id,Input.text(req.nickname(),50,"昵称"),Input.optional(req.phone(),20,"电话"),
                Input.optional(req.email(),100,"邮箱"));
        audit.success(id,"SYSTEM","UPDATE_PROFILE","USER",id);
        return account(id, false);
    }

    @Transactional
    public void changePassword(long id, Requests.PasswordChange req) {
        Rows.User user = requireUser(mapper.lockUser(id));
        if (req.currentPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
                || !encoder.matches(req.currentPassword(),user.passwordHash())) {
            throw Problem.invalid("当前密码不正确");
        }
        mapper.updatePassword(id,encoder.encode(Input.password(req.newPassword())));
        audit.success(id,"SYSTEM","CHANGE_PASSWORD","USER",id);
    }

    @Transactional
    public void resetPassword(long actor, long id, Requests.PasswordReset req) {
        requireUser(mapper.lockUser(id));
        mapper.updatePassword(id,encoder.encode(Input.password(req.newPassword())));
        audit.success(actor,"SYSTEM","RESET_PASSWORD","USER",id);
    }

    @Transactional
    public void status(long actor, long id, int newStatus) {
        Rows.Role admin = lockAdminRole();
        Rows.User user = requireUser(mapper.lockUser(id));
        if (user.status() == newStatus) return;
        if (newStatus == 0 && mapper.hasRole(id,admin.id()) && mapper.activeAdminCount() <= 1) {
            throw Problem.conflict("至少保留一个启用的管理员");
        }
        mapper.setStatus(id,Input.status(newStatus));
        audit.success(actor,"SYSTEM",newStatus == 1 ? "ENABLE_USER" : "DISABLE_USER","USER",id);
    }

    public Rows.Role lockAdminRole() {
        Rows.Role admin = mapper.lockRole("ADMIN");
        if (admin == null || admin.status() != 1) throw Problem.conflict("管理员角色配置异常");
        return admin;
    }

    public static Rows.User requireUser(Rows.User user) {
        if (user == null) throw Problem.missing("账号不存在");
        return user;
    }

    private Views.Account view(Rows.User user, boolean masked) {
        String phone = user.phone();
        String email = user.email();
        if (masked) {
            if (phone != null) phone = "***" + (phone.length() > 4 ? phone.substring(phone.length()-4) : "");
            if (email != null) email = "***" + (email.contains("@") ? email.substring(email.indexOf('@')) : "");
        }
        return new Views.Account(user.id(),user.username(),user.nickname(),phone,email,user.status(),user.createdAt(),
                mapper.userRoles(user.id()),mapper.hasIdentity(user.id()));
    }
}

