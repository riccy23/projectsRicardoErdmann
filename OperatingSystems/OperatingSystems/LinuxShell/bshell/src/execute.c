#define _GNU_SOURCE
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <string.h>
#include <sys/wait.h>
#include "shell.h"
#include "helper.h"
#include "command.h"
#include <signal.h>
#include <errno.h>
#include <pwd.h>
#include <sys/types.h>
#include <fcntl.h>
#include "statuslist.h"
#include "debug.h"
#include "execute.h"

#define READ_END 0
#define WRITE_END 1

/* do not modify this */
#ifndef NOLIBREADLINE
#include <readline/history.h>
#endif /* NOLIBREADLINE */

extern int shell_pid;
extern int fdtty;

/* do not modify this */
#ifndef NOLIBREADLINE
static int builtin_hist(char ** command){

    register HIST_ENTRY **the_list;
    register int i;
    printf("--- History --- \n");

    the_list = history_list ();
    if (the_list)
        for (i = 0; the_list[i]; i++)
            printf ("%d: %s\n", i + history_base, the_list[i]->line);
    else {
        printf("history could not be found!\n");
    }

    printf("--------------- \n");
    return 0;
}
#endif /*NOLIBREADLINE*/
void unquote(char * s){
	if (s!=NULL){
		if (s[0] == '"' && s[strlen(s)-1] == '"'){
	        char * buffer = calloc(sizeof(char), strlen(s) + 1);
			strcpy(buffer, s);
			strncpy(s, buffer+1, strlen(buffer)-2);
                        s[strlen(s)-2]='\0';
			free(buffer);
		}
	}
}

void unquote_command_tokens(char ** tokens){
    int i=0;
    while(tokens[i] != NULL) {
        unquote(tokens[i]);
        i++;
    }
}

void unquote_redirect_filenames(List *redirections){
    List *lst = redirections;
    while (lst != NULL) {
        Redirection *redirection = (Redirection *)lst->head;
        if (redirection->r_type == R_FILE) {
            unquote(redirection->u.r_file);
        }
        lst = lst->tail;
    }
}

void unquote_command(Command *cmd){
    List *lst = NULL;
    switch (cmd->command_type) {
        case C_SIMPLE:
        case C_OR:
        case C_AND:
        case C_PIPE:
        case C_SEQUENCE:
            lst = cmd->command_sequence->command_list;
            while (lst != NULL) {
                SimpleCommand *cmd_s = (SimpleCommand *)lst->head;
                unquote_command_tokens(cmd_s->command_tokens);
                unquote_redirect_filenames(cmd_s->redirections);
                lst = lst->tail;
            }
            break;
        case C_EMPTY:
        default:
            break;
    }
}

static int execute_fork(SimpleCommand *cmd_s, int background){
    char ** command = cmd_s->command_tokens;
    pid_t pid, wpid;
    pid = fork();
    if (pid==0){

        
        if(setpgid(0, pid) == -1){ //sets the processgroupID, in this case it sets the current child (pid) as the group leader
            perror("setpgid failed: ");
        }
        /* child */
        signal(SIGINT, SIG_DFL);
        signal(SIGTTOU, SIG_DFL);
        /*
         * handle redirections here, by checking if redir != NULL and then go on by using dup2 to handle the actual redirection
         */
        if (cmd_s->redirections != NULL){ //case that there are redirections
            List *redir_list = cmd_s->redirections; //points to the list that manages all the Redirection structs

           while(redir_list != NULL){ //iterate over the redirection list of structs 
            Redirection* redir = redir_list->head;
            int fd = -1;

            if(redir->r_type == R_FILE){ //handle redirection when using a file as the destination

                if(redir->r_mode == M_WRITE){ /* > */
                    fd = open(redir->u.r_file, O_WRONLY | O_CREAT, 0664);
                    
                    if(fd == -1){
                        fprintf(stderr, "%s", redir->u.r_file);
                        perror(" ");
                        exit(EXIT_FAILURE);
                    }

                    if(dup2(fd, STDOUT_FILENO) == -1){
                        perror("dup2 failed: ");
                        close(fd);
                        exit(EXIT_FAILURE);
                    }

                    close(fd);

                }else if(redir->r_mode == M_APPEND){ /* >> */
                    fd = open(redir->u.r_file, O_WRONLY | O_APPEND | O_CREAT, 0664);

                    if(fd == -1){
                        fprintf(stderr, "%s", redir->u.r_file);
                        perror(" ");
                        exit(EXIT_FAILURE);
                    }

                    if(dup2(fd, STDOUT_FILENO) == -1){
                        perror("dup2 failed: ");
                        close(fd);
                        exit(EXIT_FAILURE);
                    }
                    close(fd);

                }else if(redir->r_mode == M_READ){ /* < */
                    fd = open(redir->u.r_file, O_RDONLY);

                    if(fd == -1){
                        fprintf(stderr, "%s", redir->u.r_file);
                        perror(" ");
                        exit(EXIT_FAILURE);
                    }

                    if(dup2(fd, STDIN_FILENO) == -1){
                        perror("dup2 failed: ");
                        close(fd);
                        exit(EXIT_FAILURE);
                    }
                    close(fd);
                }

            }else if(redir->r_type == R_FD){ //handle redirection when using a file descriptor as the destination

                /* FRAGEN: Wie soll damit umgegangen werden ???  2>&1 ???*/
                //Wird anscheinend nicht gebraucht

            }else{
                fprintf(stderr, "Redirection failed for some reason...\n");
                exit(EXIT_FAILURE);
            }

            redir_list = redir_list->tail;

           } 

            
            //printf("Handling of redirection is still missing ... implement it!\n");
            //exit(0);
        }
        if (execvp(command[0], command) == -1){
            fprintf(stderr, "-bshell: %s : command not found \n", command[0]);
            perror("");
        }
        /*exec only return on error*/
        exit(EXIT_FAILURE);
    } else if (pid < 0) {
        perror("shell");

    } else {
        /*parent*/
        
        
        //add die childprocess to the statuslist
        sl_add_process(pid, pid, cmd_s->command_tokens[0]);
        

        if(setpgid(pid, pid) == -1){ //sets the processgroupID, in this case it sets the current child (pid) as the group leader
            perror("setpgid failed: ");
        }

        int status;
        if (background == 0) {
            /* wait only if no background process */
            tcsetpgrp(fdtty, pid); //gives up the terminal-control to its child
            
            /**
             * the handling here is far more complicated than this!
             * vvvvvvvvvvvvvvvvvvvvvvvvvvvvvv
             */

            wpid= waitpid(pid, &status, 0);

            if(wpid == -1){ //check if waitpid systemcall failed or not
                perror("waitpid failed: ");
                return -1;
            }else{
                //this can be done right away because the control of the terminal has to be taken back regardless of the exit code
                tcsetpgrp(fdtty, shell_pid); 


                if(WIFEXITED(status)){
                    printf("child (PID: %i) terminated via exit(%d)\n", wpid, WEXITSTATUS(status));
                    sl_correct_status(pid,WEXITSTATUS(status));
                    return WEXITSTATUS(status);

                }else if(WIFSIGNALED(status)){
                    printf("child (PID: %i) terminated via signal [%d]\n", wpid, WTERMSIG(status));
                    sl_correct_status(pid,WTERMSIG(status));
                    return WTERMSIG(status);
                }else{
                    printf("something mysteriously happend to the child (PID: %i)\n", wpid);
                    
                    return -1;
            }

            }

            //^^^^^^^^^^^^^^^^^^^^^^^^^^^^

            //this code will never be reached so it can just get commendet out
            // tcsetpgrp(fdtty, shell_pid); //takes back control after child terminated
            // return 0;

        }else if(background == 1){
             /* shell does not wait for the termination of its child, it just prints the PID and PGID of that child*/

             fprintf(stderr, "PID: %i, PGID: %i\n", pid,pid);
             fflush(stderr); //this line tells the buffer to empty its conent immediatly and write it to its destination (its even faster than printf)
            

        }

    }

    return 0;
}


static int do_execute_simple(SimpleCommand *cmd_s, int background){
    if (cmd_s==NULL){
        return 0;
    }
    if (strcmp(cmd_s->command_tokens[0],"exit")==0){

        if(cmd_s->command_tokens[1] != NULL){ //check wether the user specified a exit-value
            int exit_value = atoi(cmd_s->command_tokens[1]);
            exit(exit_value);
        }
        
        exit(0);
        
/* do not modify this */
#ifndef NOLIBREADLINE
    } else if (strcmp(cmd_s->command_tokens[0],"hist")==0){
        return builtin_hist(cmd_s->command_tokens);
#endif /* NOLIBREADLINE */
    }else if(strcmp(cmd_s->command_tokens[0], "cd") == 0){

        //case if user uses cd without any additional arguments
        if(cmd_s->command_tokens[1] == NULL){
            if(chdir(getenv("HOME")) == -1){ // getenv("HOME") contains the path to the home directory of the current user
                perror("chdir failed: ");
                return -1;
            }
            return 0;

        }else if(cmd_s->command_tokens[1] != NULL){ //contains all possible usages (cd without parameters excluded).

            if(chdir(cmd_s->command_tokens[1]) == -1){
                fprintf(stderr, "%s", cmd_s->command_tokens[1]);
                perror(" ");
                return -1;
            }

            return 0;
        }

    }else if(strcmp(cmd_s->command_tokens[0], "status") == 0){

        //Implement status cmd here !!!
        //differentiate with a counter if its the first time status was
        static int turn = 0;

        
            sl_print(); //printing the whole status list, including already terminated processes
            
       
            sl_refresh_statuses();
            sl_remove_terminated();
         
         

        return 0;

    }else {
        return execute_fork(cmd_s, background);
    }
    fprintf(stderr, "This should never happen!\n");
    exit(1);
}

/*
 * check if the command is to be executed in back- or foreground.
 *
 * For sequences, the '&' sign of the last command in the
 * sequence is checked.
 *
 * returns:
 *      0 in case of foreground execution
 *      1 in case of background execution
 *
 */
int check_background_execution(Command * cmd){
    List * lst = NULL;
    int background =0;
    switch(cmd->command_type){
    case C_SIMPLE:
        lst = cmd->command_sequence->command_list;
        background = ((SimpleCommand*) lst->head)->background;
        break;
    case C_OR: //Nothing has to be done for OR/AND because the program simply slips through to SEQUENCE because there are no breaks in OR/AND and then it does the correct thing
    case C_AND:
    case C_PIPE:
    case C_SEQUENCE:
        /*
         * last command in sequence defines whether background or
         * forground execution is specified.
         */
        lst = cmd->command_sequence->command_list;
        while (lst !=NULL){
            background = ((SimpleCommand*) lst->head)->background;
            lst=lst->tail;
        }
        break;
    case C_EMPTY:
    default:
        break;
    }
    return background;
}


int execute(Command * cmd){
    unquote_command(cmd);

    int res=0;
    List * lst=NULL;

    int execute_in_background=check_background_execution(cmd);

    //catich weird error that occurs sometimes
    if (cmd->command_sequence == NULL){
        return 1;
    }


    switch(cmd->command_type){
    case C_EMPTY:
        break;
    case C_SIMPLE:
        res=do_execute_simple((SimpleCommand*) cmd->command_sequence->command_list->head, execute_in_background);
        fflush(stderr);
        break;

    case C_OR://basicly same thing as sequence but exit everything if one program exits with code == 0

        lst = cmd->command_sequence->command_list;
        SimpleCommand* cmd_to_be_executed_or = NULL; 
        int background_flag_or = 0;
        //Iteration through the command list!

        while (lst !=NULL){
            cmd_to_be_executed_or = lst->head;

            if(lst->tail == NULL){
                background_flag_or = check_background_execution(cmd);
            }

            res = do_execute_simple(cmd_to_be_executed_or,background_flag_or);

            //only resume execution of cmds if no cmd failed
            if(res == 0){
                break;
            } 
            
        
            lst=lst->tail;
        }
        break;
    case C_AND: //basicly same thing as sequence but exit everything if one program exits with code != 0
        
        //Iteration through the command list!

        lst = cmd->command_sequence->command_list;
        SimpleCommand* cmd_to_be_executed_and = NULL; 
        int background_flag_and = 0;

        while (lst !=NULL){
            cmd_to_be_executed_and = lst->head;

            if(lst->tail == NULL){
                background_flag_and = check_background_execution(cmd);
            }

            res = do_execute_simple(cmd_to_be_executed_and,background_flag_and);

            //only resume execution of cmds if no cmd failed
            if(res != 0){
                break;
            } 
            
        
            lst=lst->tail;
        }
        break;

    case C_SEQUENCE:
        
        //printf("[%s] AND, OR and SEQUENCES  are not yet implemented ... do it ... \n", __func__);

        //Iteration through the command list!

        lst = cmd->command_sequence->command_list;
        SimpleCommand* cmd_to_be_executed = NULL; 
        int background_flag = 0;

        while (lst !=NULL){
            cmd_to_be_executed = lst->head;

            if(lst->tail == NULL){
                background_flag = check_background_execution(cmd);
            }

            res = do_execute_simple(cmd_to_be_executed,background_flag);
            
        
            lst=lst->tail;
        }
        break;

    case C_PIPE:
    {
        //printf("[%s] PIPES are not yet implemented ... do it ... \n", __func__)

        List* cmd_list = cmd->command_sequence->command_list;
        int num_of_cmds = cmd->command_sequence->command_list_len;


        //catching some common errors
        if(num_of_cmds == 0){ // is really unnecessary because is caught by parser
            res = 0;
            break;
        }

        if(num_of_cmds == 1){// is really unnecessary because is caught by parser
            res=do_execute_simple((SimpleCommand*) cmd->command_sequence->command_list->head, execute_in_background);
            fflush(stderr);
            break;
        }

        //PIPE CREATION
        int num_of_pipes = num_of_cmds - 1;
        int pipes[num_of_pipes][2];

        for(int i = 0;i<num_of_pipes;i++){
            if(pipe2(pipes[i], O_CLOEXEC) == -1){
                perror("pipe creation failed: ");
                res = 1;
                break;
            }
        }

        //Forking the children
        pid_t children[num_of_cmds];
        pid_t pgid = 0; // variable for setting the pgid for all children that are connected through a pipe

        for(int i = 0;i<num_of_cmds;i++){
            SimpleCommand* cmd_s = (SimpleCommand*) cmd_list->head;
            if((children[i] = fork()) == -1){
                perror("fork failed: ");
                res = 1;
                break;
            }

            if(children[i] == 0){
                /* child */
                setpgid(0, children[0]);
                tcsetpgrp(fdtty, getpgid(0));

                signal(SIGINT, SIG_DFL);
                signal(SIGTTOU, SIG_DFL);

                
                if (pgid == 0){ //checking if the pgid is still not set

                    pgid = getpid(); //if the pgid was not set, than take the pid of the first child as the pgid
                    
                }
                setpgid(0, pgid); //if pgid was already set then just take the current child and put it in that process group
                

                if(i>0){
                    if(dup2(pipes[i - 1][READ_END], STDIN_FILENO) == -1){
                        perror("dup failed: ");
                        res = 1;
                        exit(EXIT_FAILURE);
                    }
                }

                if(i < num_of_cmds - 1){
                    if(dup2(pipes[i][WRITE_END], STDOUT_FILENO) == -1){
                        perror("dup failed: ");
                        res = 1;
                        exit(EXIT_FAILURE);
                    }
                }

                for(int i = 0;i<num_of_pipes;i++){
                    close(pipes[i][READ_END]);
                    close(pipes[i][WRITE_END]);
                }


                //UMLEITUNGEN HIER BEHANDELN   

                execvp(cmd_s->command_tokens[0], cmd_s->command_tokens);

                perror("exec failed: ");
                exit(EXIT_FAILURE);

            }
            //PARENT HERE!


                if (pgid == 0){ //checking if the pgid is not set yet
                    pgid = children[i]; //if its not set just put the first child as the group leader
                }

                //setpgid(children[i], pgid); //if it was already set than put the current child in that group
                
            
            //adding the forked children to the statuslist
            sl_add_process(children[i], pgid, cmd_s->command_tokens[0]); //TODO: PGIDs are not correct yet

            tcsetpgrp(fdtty, children[0]);//give terminal control to the first child of die pipe chain

            cmd_list = cmd_list->tail;
        }
        /*
        if (!execute_in_background) { //give terminal control to the new Process Group
            tcsetpgrp(STDIN_FILENO, pgid);
        }*/

        //parent closing the pipes
        for(int i = 0;i<num_of_pipes;i++){
            close(pipes[i][READ_END]);
            close(pipes[i][WRITE_END]);
        }


        //parent waiting for the children
        int status;
        pid_t wpid;

        for(int i=1; i<=num_of_cmds;i++){
            wpid = waitpid(-1, &status, 0);

            if(wpid == -1){
                perror("waitpid failed: ");
                res = 1;
            }
            if(WIFEXITED(status)){
                printf("[%i]. child [PID: %i] terminated via exit(%d)\n", i, wpid, WEXITSTATUS(status));
                sl_correct_status(wpid,WEXITSTATUS(status));
                res = WEXITSTATUS(status);

            }else if(WIFSIGNALED(status)){
                printf("[%i]. child [PID: %i] terminated via signal [%d]\n", i, wpid, WTERMSIG(status));
                sl_correct_status(wpid,WTERMSIG(status));
                res = WTERMSIG(status);

            }else{
                printf("nobody knows what happend to the child... \n");
                res = 1;
            }
        
        }

        if (!execute_in_background) { //Give back control to the terminal after all chidren finished
            //tcsetpgrp(STDIN_FILENO, getpgrp());
            tcsetpgrp(fdtty, shell_pid);
        }

        printf("All children proccesses finished!\n");


        break;
    }
    
    default:
        printf("[%s] unhandled command type [%i]\n", __func__, cmd->command_type);
        break;
    }
    return res;
}

