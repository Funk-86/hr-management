package org.example.hrmanagement.module.auth.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.example.hrmanagement.common.exception.BusinessException;
import org.example.hrmanagement.module.auth.dto.PageRouteSaveDTO;
import org.example.hrmanagement.module.auth.dto.RolePermissionSaveDTO;
import org.example.hrmanagement.module.auth.entity.Permission;
import org.example.hrmanagement.module.auth.entity.Role;
import org.example.hrmanagement.module.auth.entity.RolePermission;
import org.example.hrmanagement.module.auth.mapper.PermissionMapper;
import org.example.hrmanagement.module.auth.mapper.RoleMapper;
import org.example.hrmanagement.module.auth.mapper.RolePermissionMapper;
import org.example.hrmanagement.module.auth.service.RolePermissionAdminService;
import org.example.hrmanagement.module.auth.vo.PermissionNodeVO;
import org.example.hrmanagement.module.auth.vo.RoleVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RolePermissionAdminServiceImpl implements RolePermissionAdminService {

    private final RoleMapper roleMapper;
    private final PermissionMapper permissionMapper;
    private final RolePermissionMapper rolePermissionMapper;

    @Override
    public List<RoleVO> listRoles() {
        return roleMapper.selectList(
                        new LambdaQueryWrapper<Role>()
                                .eq(Role::getStatus, 1)
                                .orderByAsc(Role::getId))
                .stream()
                .map(r -> {
                    RoleVO vo = new RoleVO();
                    vo.setId(r.getId());
                    vo.setRoleName(r.getRoleName());
                    vo.setRoleCode(r.getRoleCode());
                    vo.setDescription(r.getDescription());
                    vo.setStatus(r.getStatus());
                    return vo;
                })
                .toList();
    }

    @Override
    public List<PermissionNodeVO> permissionTree(Integer permType) {
        if (permType == null || (permType != 1 && permType != 2)) {
            throw new BusinessException("permType 应为 1(页面) 或 2(能力)");
        }
        List<Permission> list = permissionMapper.selectList(
                new LambdaQueryWrapper<Permission>()
                        .eq(Permission::getPermType, permType)
                        .eq(Permission::getStatus, 1)
                        .orderByAsc(Permission::getSortOrder)
                        .orderByAsc(Permission::getId));
        return buildTree(list);
    }

    @Override
    public List<Long> listCheckedPermissionIds(String roleCode, Integer permType) {
        Role role = requireRole(roleCode);
        if (permType == null || (permType != 1 && permType != 2)) {
            throw new BusinessException("permType 应为 1(页面) 或 2(能力)");
        }
        Map<Long, Permission> all = permissionMapper.selectList(
                        new LambdaQueryWrapper<Permission>()
                                .eq(Permission::getPermType, permType)
                                .eq(Permission::getStatus, 1))
                .stream()
                .collect(Collectors.toMap(Permission::getId, p -> p, (a, b) -> a));
        if (all.isEmpty()) {
            return List.of();
        }
        // 原样返回库中勾选，不在回显时“假展开”子孙，避免掩盖未落库的叶子
        return rolePermissionMapper.selectList(
                        new LambdaQueryWrapper<RolePermission>()
                                .eq(RolePermission::getRoleId, role.getId())
                                .in(RolePermission::getPermissionId, all.keySet()))
                .stream()
                .map(RolePermission::getPermissionId)
                .distinct()
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveRolePermissions(String roleCode, RolePermissionSaveDTO dto) {
        Role role = requireRole(roleCode);
        Integer permType = dto.getPermType();
        if (permType == null || (permType != 1 && permType != 2)) {
            throw new BusinessException("permType 应为 1(页面) 或 2(能力)");
        }

        Set<Long> typeIds = permissionMapper.selectList(
                        new LambdaQueryWrapper<Permission>()
                                .eq(Permission::getPermType, permType)
                                .select(Permission::getId))
                .stream()
                .map(Permission::getId)
                .collect(Collectors.toSet());

        if (!typeIds.isEmpty()) {
            rolePermissionMapper.delete(
                    new LambdaQueryWrapper<RolePermission>()
                            .eq(RolePermission::getRoleId, role.getId())
                            .in(RolePermission::getPermissionId, typeIds));
        }

        Set<Long> incoming = new HashSet<>();
        if (dto.getPermissionIds() != null) {
            for (Long lid : dto.getPermissionIds()) {
                if (lid != null && typeIds.contains(lid)) {
                    incoming.add(lid);
                }
            }
        }

        // 页面/能力树：勾选父节点时展开全部子孙；勾选子节点时带上祖先
        if (!incoming.isEmpty()) {
            Map<Long, Permission> all = permissionMapper.selectList(
                            new LambdaQueryWrapper<Permission>().eq(Permission::getPermType, permType))
                    .stream()
                    .collect(Collectors.toMap(Permission::getId, p -> p, (a, b) -> a));
            incoming = expandWithDescendants(incoming, all);
            incoming = expandWithAncestors(incoming, all);
        }

        for (Long permId : incoming) {
            RolePermission rp = new RolePermission();
            rp.setRoleId(role.getId());
            rp.setPermissionId(permId);
            rolePermissionMapper.insert(rp);
        }
    }

    /** 勾选父节点时，自动授予其下全部子孙权限 */
    private Set<Long> expandWithDescendants(Set<Long> ids, Map<Long, Permission> all) {
        Set<Long> result = new HashSet<>(ids);
        boolean grew;
        do {
            grew = false;
            for (Permission p : all.values()) {
                Long parentId = p.getParentId();
                if (parentId != null && parentId > 0 && result.contains(parentId) && result.add(p.getId())) {
                    grew = true;
                }
            }
        } while (grew);
        return result;
    }

    /** 勾选子节点时，自动带上祖先，保证树完整 */
    private Set<Long> expandWithAncestors(Set<Long> ids, Map<Long, Permission> all) {
        Set<Long> result = new HashSet<>(ids);
        for (Long id : ids) {
            Long pid = id;
            while (pid != null && all.containsKey(pid)) {
                result.add(pid);
                Long parentId = all.get(pid).getParentId();
                if (parentId == null || parentId == 0L || Objects.equals(parentId, pid)) {
                    break;
                }
                pid = parentId;
            }
        }
        return result;
    }

    private Role requireRole(String roleCode) {
        if (!StringUtils.hasText(roleCode)) {
            throw new BusinessException("角色编码不能为空");
        }
        Role role = roleMapper.selectOne(
                new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, roleCode.trim()));
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        return role;
    }


    @Override
    public List<PermissionNodeVO> listPageRoutes() {
        List<Permission> list = permissionMapper.selectList(
                new LambdaQueryWrapper<Permission>()
                        .eq(Permission::getPermType, 1)
                        .orderByAsc(Permission::getSortOrder)
                        .orderByAsc(Permission::getId));
        return buildTree(list);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createPageRoute(PageRouteSaveDTO dto) {
        String path = normalizePath(dto.getPath());
        Long parentId = dto.getParentId() == null ? 0L : dto.getParentId();
        if (parentId > 0) {
            Permission parent = permissionMapper.selectById(parentId);
            if (parent == null || parent.getPermType() == null || parent.getPermType() != 1) {
                throw new BusinessException("父节点不存在或不是页面菜单");
            }
        }
        String permCode = buildPagePermCode(parentId, path);
        assertPermCodeUnique(permCode, null);
        assertPathUnique(path, null);

        Permission entity = new Permission();
        entity.setParentId(parentId);
        entity.setPermName(dto.getPermName().trim());
        entity.setPermCode(permCode);
        entity.setPermType(1);
        entity.setPath(path);
        entity.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        entity.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        permissionMapper.insert(entity);

        // 新建后默认赋予超级管理员，便于立刻在侧栏看到
        Role superAdmin = roleMapper.selectOne(
                new LambdaQueryWrapper<Role>().eq(Role::getRoleCode, "SUPER_ADMIN"));
        if (superAdmin != null) {
            Long exists = rolePermissionMapper.selectCount(
                    new LambdaQueryWrapper<RolePermission>()
                            .eq(RolePermission::getRoleId, superAdmin.getId())
                            .eq(RolePermission::getPermissionId, entity.getId()));
            if (exists == null || exists == 0) {
                RolePermission rp = new RolePermission();
                rp.setRoleId(superAdmin.getId());
                rp.setPermissionId(entity.getId());
                rolePermissionMapper.insert(rp);
            }
            // 若是叶子，确保父节点也勾给超管
            if (parentId > 0) {
                Long parentBound = rolePermissionMapper.selectCount(
                        new LambdaQueryWrapper<RolePermission>()
                                .eq(RolePermission::getRoleId, superAdmin.getId())
                                .eq(RolePermission::getPermissionId, parentId));
                if (parentBound == null || parentBound == 0) {
                    RolePermission prp = new RolePermission();
                    prp.setRoleId(superAdmin.getId());
                    prp.setPermissionId(parentId);
                    rolePermissionMapper.insert(prp);
                }
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePageRoute(Long id, PageRouteSaveDTO dto) {
        Permission existing = permissionMapper.selectById(id);
        if (existing == null || existing.getPermType() == null || existing.getPermType() != 1) {
            throw new BusinessException("页面路由不存在");
        }
        String path = normalizePath(dto.getPath());
        Long parentId = dto.getParentId() == null ? 0L : dto.getParentId();
        if (Objects.equals(parentId, id)) {
            throw new BusinessException("父节点不能是自己");
        }
        if (parentId > 0) {
            Permission parent = permissionMapper.selectById(parentId);
            if (parent == null || parent.getPermType() == null || parent.getPermType() != 1) {
                throw new BusinessException("父节点不存在或不是页面菜单");
            }
        }
        String permCode = buildPagePermCode(parentId, path);
        assertPermCodeUnique(permCode, id);
        assertPathUnique(path, id);

        existing.setParentId(parentId);
        existing.setPermName(dto.getPermName().trim());
        existing.setPermCode(permCode);
        existing.setPath(path);
        if (dto.getSortOrder() != null) {
            existing.setSortOrder(dto.getSortOrder());
        }
        if (dto.getStatus() != null) {
            existing.setStatus(dto.getStatus());
        }
        permissionMapper.updateById(existing);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePageRoute(Long id) {
        Permission existing = permissionMapper.selectById(id);
        if (existing == null || existing.getPermType() == null || existing.getPermType() != 1) {
            throw new BusinessException("页面路由不存在");
        }
        Long childCount = permissionMapper.selectCount(
                new LambdaQueryWrapper<Permission>()
                        .eq(Permission::getParentId, id)
                        .eq(Permission::getPermType, 1));
        if (childCount != null && childCount > 0) {
            throw new BusinessException("请先删除子路由后再删除该分组");
        }
        rolePermissionMapper.delete(
                new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getPermissionId, id));
        permissionMapper.deleteById(id);
    }

    private String normalizePath(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new BusinessException("路由路径不能为空");
        }
        String path = raw.trim();
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        if (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        if (!path.matches("^/[a-zA-Z0-9/_\\-]+$")) {
            throw new BusinessException("路由路径仅支持字母数字、/、-、_");
        }
        return path;
    }

    private String buildPagePermCode(Long parentId, String path) {
        if (parentId == null || parentId == 0L) {
            String slug = path.startsWith("/") ? path.substring(1) : path;
            slug = slug.replace('/', '.').replace('-', '_');
            if (!StringUtils.hasText(slug)) {
                throw new BusinessException("一级菜单路径无效");
            }
            return "menu." + slug;
        }
        return "page:" + path;
    }

    private void assertPermCodeUnique(String permCode, Long excludeId) {
        LambdaQueryWrapper<Permission> q = new LambdaQueryWrapper<Permission>()
                .eq(Permission::getPermCode, permCode);
        if (excludeId != null) {
            q.ne(Permission::getId, excludeId);
        }
        Long count = permissionMapper.selectCount(q);
        if (count != null && count > 0) {
            throw new BusinessException("权限编码已存在：" + permCode);
        }
    }

    private void assertPathUnique(String path, Long excludeId) {
        LambdaQueryWrapper<Permission> q = new LambdaQueryWrapper<Permission>()
                .eq(Permission::getPermType, 1)
                .eq(Permission::getPath, path);
        if (excludeId != null) {
            q.ne(Permission::getId, excludeId);
        }
        Long count = permissionMapper.selectCount(q);
        if (count != null && count > 0) {
            throw new BusinessException("路由路径已存在：" + path);
        }
    }

    private List<PermissionNodeVO> buildTree(List<Permission> list) {
        Map<Long, PermissionNodeVO> map = new HashMap<>();
        for (Permission p : list) {
            PermissionNodeVO node = new PermissionNodeVO();
            node.setId(p.getId());
            node.setParentId(p.getParentId());
            node.setPermName(p.getPermName());
            node.setPermCode(p.getPermCode());
            node.setPermType(p.getPermType());
            node.setPath(p.getPath());
            node.setSortOrder(p.getSortOrder());
            node.setStatus(p.getStatus());
            map.put(p.getId(), node);
        }
        List<PermissionNodeVO> roots = new ArrayList<>();
        for (Permission p : list) {
            PermissionNodeVO node = map.get(p.getId());
            Long parentId = p.getParentId();
            if (parentId == null || parentId == 0L || !map.containsKey(parentId)) {
                roots.add(node);
            } else {
                map.get(parentId).getChildren().add(node);
            }
        }
        return roots;
    }
}
