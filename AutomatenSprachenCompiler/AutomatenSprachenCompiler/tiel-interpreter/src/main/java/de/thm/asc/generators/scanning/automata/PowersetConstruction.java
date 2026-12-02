package de.thm.asc.generators.scanning.automata;

import java.util.*;
import java.util.stream.Collectors;

/**
 * The Rabin-Scott powerset construction algorithm can be used to convert any nondeterministic finite automaton into a deterministic finite automaton.
 * The intuition behind that possibility is that when simulating a nfa on an input at any point you are in a superposition of any subset of states in the nfa.
 * <p>
 * The number of subsets, while exponentially larger, is still finite. So by enumerating and creating a new state in a new automaton for all relevant subsets,
 * and then creating transitions for every transition for any of the original states in a set to all other relevant subset-states, we can achieve a DFA.
 */
public class PowersetConstruction {

    public static FiniteAutomaton apply(FiniteAutomaton nfa) {
        return new PowersetConstruction(nfa).construct();
    }

    private final FiniteAutomaton nfa;
    private final FastTransitionTable fastLookup;

    protected PowersetConstruction(FiniteAutomaton nfa) {
        this.nfa = nfa;
        this.fastLookup = FastTransitionTable.construct(nfa);
    }

    private Set<State> epsilonClosure(State s) {
        return epsilonClosure(Set.of(s));
    }

    private Set<State> epsilonClosure(Set<State> s) {
        /* TODO (Aufgabe 1): Implement the calculation of the epsilon closure.*/

        Set<State> epsilonClosure = new HashSet<>();
        epsilonClosure.addAll(s);
        Stack<State> stateStack = new Stack<>();

        for (State state : s) {stateStack.push(state);} //filling up the stack with all states from s

        while (!stateStack.isEmpty()) {
            State currentState = stateStack.pop();

            Set<State> availableEpsilonStates = fastLookup.epsilonTransitions(currentState);

            for(State stackStates : availableEpsilonStates) {
                if(!epsilonClosure.contains(stackStates)) {
                    epsilonClosure.add(stackStates);
                    stateStack.push(stackStates);
                }
            }
        }
        return epsilonClosure;
    }

    public record ResultWithStateMap(
            FiniteAutomaton resultAutomaton,
            Map<State, Set<State>> originalStateMap
    ) {}

    protected ResultWithStateMap constructWithStateMap() {
        var builderDFA = new FiniteAutomatonBuilder();
        var convertedStates = new HashMap<Set<State>, State>();

        /* TODO (Aufgabe 1): Implement the powerset construction algorithm. Make sure to track the mapping from original state sets to the new states in the map above. */

        var automatonNFA = this.nfa; //this is the NFA-automaton that has to be converted to a DFA

        //setting the initial state of the DFA
        Set<State> nfaInitalState =  epsilonClosure(automatonNFA.initialState());
        var dfaInitialState = builderDFA.newState();
        builderDFA.setInitialState(dfaInitialState);
        convertedStates.put(nfaInitalState, dfaInitialState);

        //initializing the working sets
        Set<Set<State>> Q_DFA = new HashSet<>(); //this set contains all states that are later going to be present in the DFA (these are all the states of the DFA we are building)
        Q_DFA.add(nfaInitalState);
        Set<Set<State>> F_DFA = new HashSet<>(); //this set contains all the Sets of states which contain a endState from the NFA

        for(State state : nfaInitalState){ //checking if the initial NFA state is also a final state, if so then add it as a final state for the DFA
            if(automatonNFA.finalStates().contains(state)){
                F_DFA.add(nfaInitalState);
            }
        }

        //its important to use a LinkedHashSet here to preserve the order of the sets.   DOES NOT HAVE TO RELY ON CORRECT ORDER, ONLY USEFUL FOR OWN INTUITION!!
        Set<Set<State>> workList = new LinkedHashSet<>(); //this list contains all the sets of states which have not been processed yet, if this list is empty, the DFA is done.
        workList.add(nfaInitalState);

        //Process all States in the worklist
        while (!workList.isEmpty()){
            Set<State> T = workList.iterator().next(); //grabs the first element of the worklist in the added order
            workList.remove(T);

            Map<Symbol, Set<State>> map = fastLookup.symbolTransitions(T);

            for(Symbol x : map.keySet()){ //go through all symbols in the keySet of the current Set of states T
                Set<State> reachableStates = map.get(x);

                Set<State> U = epsilonClosure(reachableStates); //calculate the epsilon closure of the set of all states that can be reached with symbol x from state t

                if(!Q_DFA.contains(U)) { //check if the set of states is already in Q' , if not then add it to Q' and to the workList, so it can be processed next
                    Q_DFA.add(U);
                    workList.add(U);

                    var newState = builderDFA.newState();
                    convertedStates.put(U, newState);

                    for(State state : U){ //checking if the new constructed state contains any final states from the NFA
                        if(automatonNFA.finalStates().contains(state)){
                            F_DFA.add(U);
                            builderDFA.makeFinalState(newState);
                        }
                    }
                }
                builderDFA.addTransition(Transition.newSymbolTransition(convertedStates.get(T),convertedStates.get(U),x));
            }
        }

        return new ResultWithStateMap(
                builderDFA.result(),
                convertedStates.entrySet().stream().collect(Collectors.toMap(Map.Entry::getValue, Map.Entry::getKey))
        );
    }

    private FiniteAutomaton construct() {
        return constructWithStateMap().resultAutomaton;
    }
}
