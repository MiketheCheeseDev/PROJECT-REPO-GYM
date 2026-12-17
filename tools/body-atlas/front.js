// Front view, right half (x >= 50). Builds boundaries and cells.
const G = require('./geo');
const { B, bound, curve, U, E, Lto, assemble, sym } = G;

function silhouette(prefix) {
  return bound(prefix + 'SIL', `M 50 4
C 55.6 4 59.6 8.4 59.6 15
C 59.6 20.6 58.2 25.2 55.6 28.6
C 55 29.4 54.8 30.2 54.9 31
L 55.9 33.6
C 59.4 36 64.6 38.8 69.6 41.6
C 74.6 42.8 77.8 47.2 78 53.4
C 78.2 59.4 78.2 66 78.6 73
C 79 78.5 79.2 83.5 79.2 88
C 80.4 92 81.1 97 80.9 103
C 80.7 108 80.5 111.4 80.4 114
C 81.6 116 82.4 120 81.8 123.6
C 81.2 127 79.6 128.6 78 128.2
C 76.4 127.8 75.6 125.4 75.4 122.4
C 75.1 120.4 74.5 118 75.1 115.6
L 75.3 113.6
C 74.7 108 73.6 101 72.6 96
C 71.8 92.4 71 90 70.6 88
C 70 83 69.4 78 69.2 72
C 69 66 68.4 61 67.4 57.6
C 66.8 57.2 66.2 57.6 65.8 58.4
C 65.6 64 65.4 70 64.6 76
C 64 81 63.4 85 63.6 89
C 63.8 94 65.6 99 66.4 104
C 67 108 67.4 111 67.4 114
C 67.6 124 66.6 136 64.4 147
C 63.6 151.5 62.6 155.5 62.2 160
C 62 163 62.4 166 63 170
C 63.6 175 63.2 182 61.4 190
C 60.2 196 58.8 201 58.4 205
C 59.4 207.6 60.6 211 60.4 214
C 60.2 216 58.4 216.8 56 216.8
C 54 216.8 52.4 216.4 52.2 214.6
C 52 212 52.6 208 52.8 205
C 52.6 199 51.6 192 51.4 184
C 51.2 177 51.6 170 52.2 165
C 52.4 162.4 52.4 160 52.2 158
C 51.6 150 51.2 140 51 130
C 50.8 122 50.6 116 50 112.5`);
}

function build() {
  const S = silhouette('F');
  const s = (x, y) => ({ on: 'FSIL', near: [x, y] });
  const parts = [];
  const add = (name, muscle, segs, mirror = true) => parts.push({ name, muscle, segs, mirror });

  // shared shoulder landmarks (vertices of the outline)
  const uArmpit = U('FSIL', 67.4, 57.6);
  const uTorsoTop = U('FSIL', 65.8, 58.4);
  const uAcromion = U('FSIL', 69.6, 41.6);

  // clavicle: sternum to acromion
  curve('CLAV', [[50, 40.4], [55.5, 39.6], [62.5, 40.9], { on: 'FSIL', u: uAcromion }]);
  // neck / trap
  curve('NT', [s(55.4, 32.4), [55.9, 35], [56.4, 37.6], { on: 'CLAV', near: [56.8, 39.8] }]);
  curve('JAW', [[50, 31.4], [52.4, 31.4], [54.2, 30.6], s(55.2, 29.2)]);
  // deltopectoral groove from clavicle to armpit
  curve('DP', [{ on: 'CLAV', near: [63, 40.8] }, [63.6, 47.5], [65.4, 54], { on: 'FSIL', u: uArmpit }]);
  // delt bottom on the arm: armpit to insertion, then to the outer edge
  curve('DB', [{ on: 'FSIL', u: uArmpit }, [70.2, 60.2], [73, 63.6], [75.4, 66.8], 'L', s(77.9, 67.4)]);
  // front / side delt split
  curve('DS', [{ on: 'CLAV', near: [68.2, 41.6] }, [73.4, 46.6], [74.6, 57], { on: 'DB', near: [75.4, 66.8] }]);
  // upper / lower chest
  curve('CS', [[50, 49.6], [55, 49.6], [60, 48.6], { on: 'DP', near: [65, 47.6] }]);
  // pec bottom: torso top at armpit to sternum
  curve('PB', [{ on: 'FSIL', u: uTorsoTop }, [63.6, 65.2], [56.6, 68.6], [50, 66.8]]);

  // arm
  curve('EL', [s(70.4, 85), [72.8, 85.8], [76.4, 85.8], s(79, 85.4)]);
  curve('BB', [{ on: 'DB', near: [71.4, 61.6] }, [72.6, 68], [73.6, 78], { on: 'EL', near: [74.6, 85.9] }]);
  curve('WR', [s(75.3, 113.6), [77, 114.4], [79, 114.4], s(80.4, 114)]);
  curve('FB', [{ on: 'EL', near: [75.4, 85.9] }, [76.2, 95], [78.4, 104], { on: 'WR', near: [78.9, 114.3] }]);

  // torso
  curve('LS', [{ on: 'PB', near: [58.4, 68.1] }, [58.6, 76], [58.2, 85], [57.6, 91.4], [57.2, 96], [56.6, 101], [55.6, 105.6]]);
  curve('IG', [s(66.1, 101.6), [62.2, 104], [58.2, 106.4], { on: 'LS', u: B.LS.n }, 'L', [50, 112]]);
  curve('A1', [[50, 75.2], [53, 75.2], [56, 74.8], { on: 'LS', near: [58.6, 74.6] }]);
  curve('A2', [[50, 83.6], [53, 83.6], [56, 83.2], { on: 'LS', near: [58.3, 83] }]);
  curve('A3', [[50, 92], [53, 92], [55.4, 91.6], { on: 'LS', near: [57.6, 91.4] }]);
  // serratus / oblique border with fingers
  curve('SO', [{ on: 'PB', near: [61.6, 66.6] }, [62.2, 68.4], [61.8, 69.6], [62.6, 70.8],
    [63.4, 72], [62.8, 73.4], [63.6, 74.6], [64.1, 75.4], [64.4, 76], s(64.6, 77)]);
  curve('OS', [{ on: 'LS', near: [57.9, 87.4] }, [59.6, 87], [61.8, 86.4], s(63.6, 86)]);

  // thigh
  curve('QA', [{ on: 'IG', near: [58.8, 106.2] }, [57.6, 120], [53.8, 134], s(51.2, 144)]);
  curve('KN', [s(62.3, 156.6), [61, 154.6], [57.6, 153.6], [55.6, 155.6], [54.6, 156.6], [53.6, 158.4], s(52.3, 159.2)]);
  curve('VL', [{ on: 'IG', near: [61.6, 105.2] }, [62.6, 120], [62.6, 140], { on: 'KN', near: [60.2, 154.6] }]);
  curve('RM', [{ on: 'QA', near: [55.8, 128] }, [58.4, 136], [58.6, 146], { on: 'KN', near: [56.4, 154.8] }]);
  curve('KB', [s(52.3, 165.4), [54.6, 163.6], [59.6, 163.4], s(62.6, 165.6)]);
  curve('CB', [{ on: 'KB', near: [54.8, 164.2] }, [57, 172], [56.8, 186], s(51.8, 194)]);
  curve('CO', [{ on: 'KB', near: [61.4, 164.6] }, [60.6, 174], [60.2, 186], s(60.8, 192.4)]);
  curve('AN', [s(52.8, 205), [54.6, 205.6], [56.8, 205.6], s(58.4, 205)]);


  const u = (b, x, y) => U(b, x, y);
  // ---- cells
  // neck (neutral, symmetric)
  add('neck', null, sym(assemble([
    E('JAW', 'start', 'end'),
    E('FSIL', u('FSIL', 55.2, 29.2), u('FSIL', B.NT.at(0)[0], B.NT.at(0)[1])),
    E('NT', 'start', 'end'),
    E('CLAV', B.CLAV.near(...B.NT.at(B.NT.n)), 'start'),
  ], false, 'neck')), false);

  add('traps upper', 'TRAPS', assemble([
    E('NT', 'end', 'start'),
    E('FSIL', u('FSIL', ...B.NT.at(0)), uAcromion),
    E('CLAV', 'end', B.CLAV.near(...B.NT.at(B.NT.n))),
  ], true, 'traps'));

  const clavDP = B.CLAV.near(...B.DP.at(0));
  const clavDS = B.CLAV.near(...B.DS.at(0));
  const dpCS = B.DP.near(...B.CS.at(B.CS.n));
  const dbDS = B.DB.near(...B.DS.at(B.DS.n));
  const dbBB = B.DB.near(...B.BB.at(0));

  add('chest upper', 'CHEST', assemble([
    E('CLAV', 'start', clavDP),
    E('DP', 'start', dpCS),
    E('CS', 'end', 'start'),
    Lto([50, 40.4]),
  ], true, 'chest upper'));

  add('chest lower', 'CHEST', assemble([
    E('CS', 'start', 'end'),
    E('DP', dpCS, 'end'),
    E('FSIL', uArmpit, uTorsoTop),
    E('PB', 'start', 'end'),
    Lto([50, 49.6]),
  ], true, 'chest lower'));

  add('front delts', 'FRONT_DELTS', assemble([
    E('CLAV', clavDP, clavDS),
    E('DS', 'start', 'end'),
    E('DB', dbDS, 0),
    E('DP', 'end', 'start'),
  ], true, 'front delt'));

  add('side delts', 'SIDE_DELTS', assemble([
    E('CLAV', clavDS, 'end'),
    E('FSIL', uAcromion, u('FSIL', ...B.DB.at(B.DB.n))),
    E('DB', 'end', dbDS),
    E('DS', 'end', 'start'),
  ], true, 'side delt'));

  const elBB = B.EL.near(...B.BB.at(B.BB.n));
  const elFB = B.EL.near(...B.FB.at(0));
  const uElIn = u('FSIL', ...B.EL.at(0)), uElOut = u('FSIL', ...B.EL.at(B.EL.n));
  add('biceps short head', 'BICEPS', assemble([
    E('DB', 0, dbBB),
    E('BB', 'start', 'end'),
    E('EL', elBB, 'start'),
    E('FSIL', uElIn, uArmpit),
  ], true, 'biceps short'));
  add('biceps long head', 'BICEPS', assemble([
    E('BB', 'end', 'start'),
    E('DB', dbBB, 'end'),
    E('FSIL', u('FSIL', ...B.DB.at(B.DB.n)), uElOut),
    E('EL', 'end', elBB),
  ], true, 'biceps long'));

  const wrFB = B.WR.near(...B.FB.at(B.FB.n));
  const uWrIn = u('FSIL', ...B.WR.at(0)), uWrOut = u('FSIL', ...B.WR.at(B.WR.n));
  add('forearm flexors', 'FOREARMS', assemble([
    E('EL', 'start', elFB),
    E('FB', 'start', 'end'),
    E('WR', wrFB, 'start'),
    E('FSIL', uWrIn, uElIn),
  ], true, 'flexors'));
  add('brachioradialis', 'FOREARMS', assemble([
    E('FB', 'end', 'start'),
    E('EL', elFB, 'end'),
    E('FSIL', uElOut, uWrOut),
    E('WR', 'end', wrFB),
  ], true, 'brachioradialis'));
  add('hand', null, assemble([
    E('FSIL', uWrOut, uWrIn),
    E('WR', 'start', 'end'),
  ], true, 'hand'));

  // torso
  const pbLS = B.PB.near(...B.LS.at(0));
  const pbSO = B.PB.near(...B.SO.at(0));
  const uSO = u('FSIL', ...B.SO.at(B.SO.n));
  const uOS = u('FSIL', ...B.OS.at(B.OS.n));
  const uIG = u('FSIL', ...B.IG.at(0));
  const lsA = (n) => B.LS.near(...B[n].at(B[n].n));
  const lsOS = B.LS.near(...B.OS.at(0));
  const igLS = B.IG.near(...B.LS.at(B.LS.n));

  add('serratus', null, assemble([
    E('PB', 'start', pbSO),
    E('SO', 'start', 'end'),
    E('FSIL', uSO, uTorsoTop),
  ], true, 'serratus'));

  add('abs upper', 'ABS', assemble([
    E('PB', pbLS, 'end'),
    Lto([50, 75.2]),
    E('A1', 'start', 'end'),
    E('LS', lsA('A1'), 0),
  ], true, 'abs1'));
  add('abs middle', 'ABS', assemble([
    E('A1', 'end', 'start'),
    Lto([50, 83.6]),
    E('A2', 'start', 'end'),
    E('LS', lsA('A2'), lsA('A1')),
  ], true, 'abs2'));
  add('abs lower', 'ABS', assemble([
    E('A2', 'end', 'start'),
    Lto([50, 92]),
    E('A3', 'start', 'end'),
    E('LS', lsA('A3'), lsA('A2')),
  ], true, 'abs3'));
  add('abs below the navel', 'ABS', sym(assemble([
    E('A3', 'start', 'end'),
    E('LS', lsA('A3'), 'end'),
    E('IG', igLS, 'end'),
  ], false, 'lower abs')), false);

  add('obliques upper', 'OBLIQUES', assemble([
    E('PB', pbSO, pbLS),
    E('LS', 0, lsOS),
    E('OS', 'start', 'end'),
    E('FSIL', uOS, uSO),
    E('SO', 'end', 'start'),
  ], true, 'obliques upper'));
  add('obliques lower', 'OBLIQUES', assemble([
    E('OS', 'end', 'start'),
    E('LS', lsOS, 'end'),
    E('IG', igLS, 0),
    E('FSIL', uIG, uOS),
  ], true, 'obliques lower'));

  // thigh
  const igVL = B.IG.near(...B.VL.at(0));
  const igQA = B.IG.near(...B.QA.at(0));
  const qaRM = B.QA.near(...B.RM.at(0));
  const knVL = B.KN.near(...B.VL.at(B.VL.n));
  const knRM = B.KN.near(...B.RM.at(B.RM.n));
  const uKnO = u('FSIL', ...B.KN.at(0)), uKnI = u('FSIL', ...B.KN.at(B.KN.n));
  const uQA = u('FSIL', ...B.QA.at(B.QA.n));
  const uCrotch = B.FSIL.n;
  add('quads outer', 'QUADS', assemble([
    E('IG', 0, igVL),
    E('VL', 'start', 'end'),
    E('KN', knVL, 0),
    E('FSIL', uKnO, uIG),
  ], true, 'quads outer'));
  add('quads middle', 'QUADS', assemble([
    E('IG', igVL, igQA),
    E('QA', 'start', qaRM),
    E('RM', 'start', 'end'),
    E('KN', knRM, knVL),
    E('VL', 'end', 'start'),
  ], true, 'quads middle'));
  add('quads inner', 'QUADS', assemble([
    E('QA', qaRM, 'end'),
    E('FSIL', uQA, uKnI),
    E('KN', 'end', knRM),
    E('RM', 'end', 'start'),
  ], true, 'quads inner'));
  add('adductors', 'ADDUCTORS', assemble([
    E('IG', igQA, 'end'),
    Lto([50, 112.5]),
    E('FSIL', uCrotch, uQA),
    E('QA', 'end', 'start'),
  ], true, 'adductors'));

  const uKbI = u('FSIL', ...B.KB.at(0)), uKbO = u('FSIL', ...B.KB.at(B.KB.n));
  add('knee', null, assemble([
    E('KN', 0, 'end'),
    E('FSIL', uKnI, uKbI),
    E('KB', 'start', 'end'),
    E('FSIL', uKbO, uKnO),
  ], true, 'knee'));

  const kbCB = B.KB.near(...B.CB.at(0));
  const kbCO = B.KB.near(...B.CO.at(0));
  const uCB = u('FSIL', ...B.CB.at(B.CB.n));
  const uCO = u('FSIL', ...B.CO.at(B.CO.n));
  const uAnI = u('FSIL', ...B.AN.at(0)), uAnO = u('FSIL', ...B.AN.at(B.AN.n));
  add('calves inner head', 'CALVES', assemble([
    E('KB', 0, kbCB),
    E('CB', 'start', 'end'),
    E('FSIL', uCB, uKbI),
  ], true, 'calf'));
  add('calves outer edge', 'CALVES', assemble([
    E('KB', kbCO, 'end'),
    E('FSIL', uKbO, uCO),
    E('CO', 'end', 'start'),
  ], true, 'calf outer'));
  add('shin', null, assemble([
    E('KB', kbCB, kbCO),
    E('CO', 'start', 'end'),
    E('FSIL', uCO, uAnO),
    E('AN', 'end', 'start'),
    E('FSIL', uAnI, uCB),
    E('CB', 'end', 'start'),
  ], true, 'shin'));
  add('foot', null, assemble([
    E('AN', 'start', 'end'),
    E('FSIL', uAnO, uAnI),
  ], true, 'foot'));

  return { sil: sym(S.sub(0, S.n)), parts };
}

module.exports = { build, silhouette };
