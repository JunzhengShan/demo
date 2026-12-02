package com.rescue.mapper;

import com.rescue.entity.Rows;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Param;

public interface SystemMapper {
    Rows.User findUser(long id);
    Rows.User findByUsername(String username);
    Rows.User lockUser(long id);
    Rows.LoginState loginState(long id);
    List<Rows.Authority> authorities(long id);
    long lastId();
    int insertUser(@Param("username") String username, @Param("nickname") String nickname, @Param("hash") String hash);
    int updateProfile(@Param("id") long id, @Param("nickname") String nickname, @Param("phone") String phone,
                      @Param("email") String email);
    int updatePassword(@Param("id") long id, @Param("hash") String hash);
    int setStatus(@Param("id") long id, @Param("status") int status);
    int bumpSessionVersion(long id);
    int recordLogin(long id);
    List<Rows.User> userList(@Param("q") String q, @Param("status") Integer status,
                            @Param("offset") int offset, @Param("size") int size);
    long userCount(@Param("q") String q, @Param("status") Integer status);

    Rows.Role findRole(String code);
    Rows.Role lockRole(String code);
    List<Rows.Role> roles();
    List<Rows.Role> userRoles(long id);
    boolean hasRole(@Param("userId") long userId, @Param("roleId") long roleId);
    long activeAdminCount();
    long assignedAdminCount();
    int addRole(@Param("userId") long userId, @Param("roleId") long roleId, @Param("actor") Long actor);
    int removeRole(@Param("userId") long userId, @Param("roleId") long roleId);
    List<Rows.Permission> permissions();
    List<String> rolePermissions(long roleId);
    int clearPermissions(long roleId);
    int insertPermissions(@Param("roleId") long roleId, @Param("codes") Set<String> codes);
    boolean hasVolunteerProfile(long id);
    boolean hasAdoptionBlacklist(long id);

    boolean hasIdentity(long userId);
    Rows.Identity getIdentity(long userId);
    int bindIdentity(@Param("userId") long userId, @Param("name") String name, @Param("cipher") byte[] cipher,
                     @Param("digest") String digest);

    List<Rows.DictType> dictTypes(@Param("q") String q, @Param("offset") int offset, @Param("size") int size);
    long dictTypeCount(@Param("q") String q);
    Rows.DictType getDictType(long id);
    Rows.DictType lockDictType(long id);
    int addDictType(@Param("code") String code, @Param("name") String name, @Param("description") String description,
                    @Param("status") int status);
    int editDictType(@Param("id") long id, @Param("name") String name, @Param("description") String description,
                     @Param("status") int status);
    List<Rows.DictItem> dictItems(@Param("typeId") long typeId, @Param("offset") int offset, @Param("size") int size);
    long dictItemCount(long typeId);
    Rows.DictItem getDictItem(@Param("typeId") long typeId, @Param("id") long id);
    int addDictItem(@Param("typeId") long typeId, @Param("code") String code, @Param("label") String label,
                    @Param("order") int order, @Param("status") int status);
    int editDictItem(@Param("typeId") long typeId, @Param("id") long id, @Param("label") String label,
                     @Param("order") int order, @Param("status") int status);

    List<Rows.Notice> notices(@Param("q") String q, @Param("published") boolean published,
                              @Param("offset") int offset, @Param("size") int size);
    long noticeCount(@Param("q") String q, @Param("published") boolean published);
    Rows.Notice getNotice(@Param("id") long id, @Param("published") boolean published);
    Rows.Notice lockNotice(long id);
    int addNotice(@Param("actor") long actor, @Param("title") String title,
                  @Param("content") String content, @Param("type") String type);
    int editNotice(@Param("id") long id, @Param("title") String title,
                   @Param("content") String content, @Param("type") String type);
    int publishNotice(long id);
    int withdrawNotice(long id);

    int addLog(@Param("actor") Long actor, @Param("module") String module, @Param("operation") String operation,
               @Param("business") String business, @Param("objectId") Long objectId, @Param("result") int result);
    List<Rows.Audit> logs(@Param("module") String module, @Param("result") Integer result,
                         @Param("offset") int offset, @Param("size") int size);
    long logCount(@Param("module") String module, @Param("result") Integer result);
}

