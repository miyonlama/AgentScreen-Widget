(() => {
  try {
    const actions = new Set(['media.previous', 'media.play', 'media.pause', 'media.next', 'media.open', 'media.setup']);
    const viewportWidth = window.innerWidth;
    const viewportHeight = window.innerHeight;
    const regions = [];
    const fail = message => { throw new Error(message); };
    const intersects = (a, b) => a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top;
    const hidden = element => {
      if (element.disabled || element.matches(':disabled') || element.getAttribute('aria-disabled') === 'true' || element.closest('[inert]')) return true;
      for (let node = element; node; node = node.parentElement) {
        const style = getComputedStyle(node);
        if (style.display === 'none' || ['hidden', 'collapse'].includes(style.visibility) ||
            Number(style.opacity) === 0 || style.contentVisibility === 'hidden') return true;
      }
      return element.getClientRects().length === 0;
    };
    for (const element of document.querySelectorAll('[data-agent-action]')) {
      if (hidden(element)) continue;
      const rect = element.getBoundingClientRect();
      if (rect.width === 0 || rect.height === 0) continue;
      const action = element.getAttribute('data-agent-action');
      if (!actions.has(action)) fail('Unsupported native action: ' + action);
      const label = (element.getAttribute('aria-label') || element.textContent || '').trim();
      if (!label || label.length > 160) fail('Action label must contain 1–160 characters');
      if (![rect.left, rect.top, rect.right, rect.bottom].every(Number.isFinite) || rect.right <= rect.left || rect.bottom <= rect.top) fail('Invalid action bounds');
      if (rect.left < 0 || rect.top < 0 || rect.right > viewportWidth || rect.bottom > viewportHeight) fail('Action clips outside viewport');
      for (let node = element; node; node = node.parentElement) {
        const style = getComputedStyle(node);
        if (style.rotate && !['none', '0deg', '0rad', '0turn'].includes(style.rotate)) fail('Rotated action ancestor is not axis aligned');
        if (style.scale && style.scale !== 'none' && style.scale.split(/\s+/).some(value => !Number.isFinite(Number(value)) || Number(value) <= 0)) fail('Invalid axis scale on action ancestor');
        if (style.transform && style.transform !== 'none') {
          const match = /^matrix\(([^)]+)\)$/.exec(style.transform);
          if (!match) fail('Unsupported action ancestor transform');
          const matrix = match[1].split(',').map(Number);
          if (matrix.length !== 6 || !matrix.every(Number.isFinite) || matrix[0] <= 0 || matrix[3] <= 0 || Math.abs(matrix[1]) > 1e-8 || Math.abs(matrix[2]) > 1e-8) fail('Action transform must be positive and axis aligned');
        }
        if ((style.clipPath && style.clipPath !== 'none') || (style.maskImage && style.maskImage !== 'none') || (style.clip && style.clip !== 'auto')) fail('Clipped action ancestor is unsupported');
        if (node !== element && ['hidden', 'clip', 'auto', 'scroll'].some(value => style.overflowX === value || style.overflowY === value)) {
          const outer = node.getBoundingClientRect();
          const sx = outer.width / node.offsetWidth;
          const sy = outer.height / node.offsetHeight;
          const left = outer.left + node.clientLeft * sx;
          const top = outer.top + node.clientTop * sy;
          if ((style.overflowX !== 'visible' && (rect.left < left || rect.right > left + node.clientWidth * sx)) ||
              (style.overflowY !== 'visible' && (rect.top < top || rect.bottom > top + node.clientHeight * sy))) fail('Action clips inside ancestor');
        }
      }
      if (document.elementFromPoint) {
        const inset = Math.min(1, rect.width / 4, rect.height / 4);
        const points = [[rect.left + inset, rect.top + inset], [rect.right - inset, rect.top + inset],
          [rect.left + inset, rect.bottom - inset], [rect.right - inset, rect.bottom - inset],
          [(rect.left + rect.right) / 2, (rect.top + rect.bottom) / 2]];
        if (points.some(([x, y]) => !element.contains(document.elementFromPoint(x, y)))) fail('Action is covered or cannot receive taps');
      }
      const region = {id: regions.length, action, label, left: rect.left, top: rect.top, right: rect.right, bottom: rect.bottom};
      if (regions.some(other => intersects(other, region))) fail('Native action regions overlap');
      regions.push(region);
      if (regions.length > 8) fail('At most eight native action regions are supported');
    }
    return {viewportWidth, viewportHeight, regions};
  } catch (error) { return {error: error.message || 'Action capture failed'}; }
})()
