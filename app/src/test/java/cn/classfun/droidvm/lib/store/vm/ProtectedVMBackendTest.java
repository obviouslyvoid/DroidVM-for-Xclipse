package cn.classfun.droidvm.lib.store.vm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import cn.classfun.droidvm.lib.store.base.DataItem;

public class ProtectedVMBackendTest {
    @Test
    public void pseudoUnprotectedRequiresCrosvmGunyah() {
        assertTrue(ProtectedVM.supportsPseudoUnprotected(VMBackend.CROSVM, VMHypervisor.GUNYAH));
        for (var backend : VMBackend.values()) {
            for (var hypervisor : VMHypervisor.values()) {
                if (backend == VMBackend.CROSVM && hypervisor == VMHypervisor.GUNYAH) continue;
                assertFalse(ProtectedVM.supportsPseudoUnprotected(backend, hypervisor));
                assertEquals(ProtectedVM.PROTECTED_NORMAL,
                    ProtectedVM.resolveFor(ProtectedVM.PSEUDO_UNPROTECTED, backend, hypervisor));
            }
        }
    }

    @Test
    public void realProtectedModesArePreserved() {
        for (var mode : ProtectedVM.values()) {
            if (mode == ProtectedVM.PSEUDO_UNPROTECTED) continue;
            assertEquals(mode, ProtectedVM.resolveFor(mode, VMBackend.CROSVM, VMHypervisor.GENIEZONE));
        }
    }

    @Test
    public void nativeUnprotectedHostsSkipPseudoUnprotected() {
        assertEquals(ProtectedVM.PSEUDO_UNPROTECTED,
            ProtectedVM.defaultFor(VMBackend.CROSVM, VMHypervisor.GUNYAH, false));
        assertEquals(ProtectedVM.PROTECTED_NORMAL,
            ProtectedVM.defaultFor(VMBackend.CROSVM, VMHypervisor.GUNYAH, true));
        assertEquals(ProtectedVM.PROTECTED_NORMAL,
            ProtectedVM.defaultFor(VMBackend.CROSVM, VMHypervisor.KVM, false));
    }

    @Test
    public void kvmOffersOnlyUnprotected() {
        for (var backend : new VMBackend[]{VMBackend.CROSVM, VMBackend.QEMU}) {
            assertFalse(ProtectedVM.supportsProtected(backend, VMHypervisor.KVM));
            for (var mode : ProtectedVM.values())
                assertEquals(ProtectedVM.PROTECTED_NORMAL,
                    ProtectedVM.resolveFor(mode, backend, VMHypervisor.KVM));
        }
        assertTrue(ProtectedVM.supportsProtected(VMBackend.AVF, VMHypervisor.KVM));
        assertTrue(ProtectedVM.supportsProtected(VMBackend.CROSVM, VMHypervisor.GUNYAH));
    }

    @Test
    public void missingModeFollowsTheDaemonLaunchDefault() {
        var item = DataItem.newObject();
        item.set("backend", "crosvm");
        item.set("hypervisor", "kvm");
        assertEquals(ProtectedVM.PROTECTED_NORMAL, ProtectedVM.of(item));
        assertFalse(ProtectedVM.lendsGuestMemory(item));
        item.set("protected_vm", "protected_protected");
        assertEquals(ProtectedVM.PROTECTED_NORMAL, ProtectedVM.of(item));
        item.remove("protected_vm");
        item.set("hypervisor", "gunyah");
        assertEquals(ProtectedVM.PROTECTED_WITHOUT_FIRMWARE, ProtectedVM.of(item));
        item.set("protected_vm", "pseudo_unprotected");
        assertEquals(ProtectedVM.PSEUDO_UNPROTECTED, ProtectedVM.of(item));
    }
}
